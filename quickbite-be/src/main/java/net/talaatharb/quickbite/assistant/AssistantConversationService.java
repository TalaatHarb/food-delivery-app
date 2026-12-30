package net.talaatharb.quickbite.assistant;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.assistant.AssistantModels.ChatMessage;
import net.talaatharb.quickbite.assistant.AssistantModels.HistoryMessage;
import net.talaatharb.quickbite.assistant.AssistantModels.HistoryPage;
import net.talaatharb.quickbite.assistant.ToolModels.ToolOutput;

/** Owns the chat_messages table: one conversation per user, with checkpoints that archive old messages. */
@Service
class AssistantConversationService {
	enum MessageType { SYSTEM, USER, ASSISTANT, TOOL_CALL, TOOL_RESULT, CHECKPOINT }

	enum Status { STREAMING, COMPLETE, INTERRUPTED, FAILED }

	/** A started turn: the row that receives the reply and the stored context to send to the model. */
	record Turn(long replyId, List<ChatMessage> context) {}

	/** Old messages ready to be summarized. The previous checkpoint, if any, is included in the transcript. */
	record Compaction(long lastMessageId, Long previousCheckpointId, String transcript) {}

	private record StoredMessage(long id, MessageType type, String content) {}

	private static final int MIN_COMPACTION_MESSAGES = 4;
	private static final int MAX_TRANSCRIPT_CHARS = 60_000;
	private static final int MAX_TRANSCRIPT_MESSAGE_CHARS = 4_000;
	private static final String MODEL_VISIBLE = """
			user_id = ? AND message_type IN ('USER', 'ASSISTANT') AND archived_at IS NULL
			AND flagged = FALSE AND status <> 'STREAMING' AND content <> ''""";

	private final JdbcTemplate jdbc;

	AssistantConversationService(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Saves the user's message and an empty streaming reply. An unfinished earlier reply is interrupted. */
	@Transactional
	public Turn begin(String userId, String content, String systemPrompt, int maxHistory, String provider, String model) {
		jdbc.update("""
				UPDATE chat_messages SET status = 'INTERRUPTED', in_flight_user_id = NULL, updated_at = CURRENT_TIMESTAMP
				WHERE in_flight_user_id = ?""", userId);
		List<String> previousPrompt = jdbc.queryForList("""
				SELECT content FROM chat_messages WHERE user_id = ? AND message_type = 'SYSTEM'
				ORDER BY id DESC LIMIT 1""", String.class, userId);
		String prompt = storable(systemPrompt);
		if (!prompt.isBlank() && (previousPrompt.isEmpty() || !previousPrompt.getFirst().equals(prompt))) {
			insert(userId, MessageType.SYSTEM, prompt, null);
		}
		insert(userId, MessageType.USER, content, null);
		List<ChatMessage> context = context(userId, maxHistory);
		return new Turn(insertReply(userId, provider, model), context);
	}

	/** Records a message stopped by a guardrail. It stays visible to the user but is never sent to the model. */
	public void saveFlagged(String userId, String content, String reason) {
		insert(userId, MessageType.USER, content, reason);
	}

	/** Records one tool call and its result. They are kept for auditing: users and later turns never see them. */
	@Transactional
	public void saveToolUse(String userId, ToolOutput output) {
		String name = shorten(output.call().name(), 200);
		String callId = shorten(output.call().id(), 255);
		String arguments = output.call().arguments() == null ? "" : output.call().arguments().toString();
		insertToolMessage(userId, MessageType.TOOL_CALL, arguments, name, callId, Status.COMPLETE, null);
		insertToolMessage(userId, MessageType.TOOL_RESULT, output.content(), name, callId,
				output.success() ? Status.COMPLETE : Status.FAILED, output.flagReason());
	}

	/** Saves the text streamed so far; false means a newer message has replaced this reply. */
	public boolean saveProgress(long replyId, String content) {
		return jdbc.update("""
				UPDATE chat_messages SET content = ?, updated_at = CURRENT_TIMESTAMP
				WHERE id = ? AND status = 'STREAMING'""", storable(content), replyId) == 1;
	}

	/** Saves the final text; false means a newer message has already replaced this reply. */
	public boolean finish(long replyId, String content, Status status) {
		return jdbc.update("""
				UPDATE chat_messages SET content = ?, status = ?, in_flight_user_id = NULL, updated_at = CURRENT_TIMESTAMP
				WHERE id = ? AND status = 'STREAMING'""", storable(content), status.name(), replyId) == 1;
	}

	/** User-visible messages in chronological order, newest page first. Archived messages are included. */
	public HistoryPage history(String userId, Long before, int size) {
		if (size < 1 || size > 100) bad("size must be between 1 and 100");
		if (before != null && before < 1) bad("before must be a positive message ID");
		List<HistoryMessage> rows = jdbc.query("""
				SELECT id, message_type, content, status, flagged, created_at FROM chat_messages
				WHERE user_id = ? AND id < ? AND message_type IN ('USER', 'ASSISTANT') AND content <> ''
				ORDER BY id DESC LIMIT ?""",
				(rs, row) -> new HistoryMessage(rs.getLong("id"), role(MessageType.valueOf(rs.getString("message_type"))),
						rs.getString("content"), rs.getString("status"), rs.getBoolean("flagged"),
						rs.getTimestamp("created_at").toInstant()),
				userId, before == null ? Long.MAX_VALUE : before, size + 1);
		boolean more = rows.size() > size;
		List<HistoryMessage> page = (more ? rows.subList(0, size) : rows).reversed();
		return new HistoryPage(List.copyOf(page), more ? page.getFirst().id() : null);
	}

	/** Picks the older part of the conversation once it fills the history window sent to the model. */
	public Optional<Compaction> compactable(String userId, int maxHistory) {
		List<StoredMessage> active = stored("SELECT id, message_type, content FROM chat_messages WHERE "
				+ MODEL_VISIBLE + " ORDER BY id", userId);
		int window = Math.max(maxHistory, MIN_COMPACTION_MESSAGES);
		if (active.size() < window) return Optional.empty();
		int cut = active.size() - window / 2;
		while (cut < active.size() && active.get(cut).type() != MessageType.USER) cut++;

		Optional<StoredMessage> previous = checkpoint(userId);
		StringBuilder transcript = new StringBuilder();
		previous.ifPresent(message -> transcript.append("Earlier summary: ").append(message.content()).append("\n\n"));
		long last = 0;
		for (StoredMessage message : active.subList(0, cut)) {
			if (last != 0 && transcript.length() > MAX_TRANSCRIPT_CHARS) break;
			String content = message.content();
			transcript.append(role(message.type())).append(": ")
					.append(content, 0, Math.min(content.length(), MAX_TRANSCRIPT_MESSAGE_CHARS)).append("\n\n");
			last = message.id();
		}
		return Optional.of(new Compaction(last, previous.map(StoredMessage::id).orElse(null), transcript.toString()));
	}

	/** Stores the summary and archives what it covers, unless another compaction finished first. */
	@Transactional
	public boolean compact(String userId, Compaction compaction, String summary) {
		Long current = checkpoint(userId).map(StoredMessage::id).orElse(null);
		if (!java.util.Objects.equals(current, compaction.previousCheckpointId())) return false;
		if (compaction.previousCheckpointId() != null) {
			int replaced = jdbc.update("""
					UPDATE chat_messages SET archived_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP
					WHERE id = ? AND archived_at IS NULL""", compaction.previousCheckpointId());
			if (replaced == 0) return false;
		}
		// Locking the newest covered message makes concurrent compactions of the same range run one at a time.
		int claimed = jdbc.update("UPDATE chat_messages SET archived_at = CURRENT_TIMESTAMP WHERE id = ? AND archived_at IS NULL",
				compaction.lastMessageId());
		if (claimed == 0) throw new IllegalStateException("The conversation was already compacted");
		long checkpoint = insert(userId, MessageType.CHECKPOINT, summary, null);
		jdbc.update("""
				UPDATE chat_messages SET archived_at = COALESCE(archived_at, CURRENT_TIMESTAMP), checkpoint_id = ?,
				updated_at = CURRENT_TIMESTAMP WHERE user_id = ? AND id <= ? AND checkpoint_id IS NULL""",
				checkpoint, userId, compaction.lastMessageId());
		if (compaction.previousCheckpointId() != null) {
			jdbc.update("UPDATE chat_messages SET checkpoint_id = ? WHERE id = ?", checkpoint, compaction.previousCheckpointId());
		}
		return true;
	}

	private List<ChatMessage> context(String userId, int maxHistory) {
		List<StoredMessage> recent = stored("SELECT id, message_type, content FROM chat_messages WHERE "
				+ MODEL_VISIBLE + " ORDER BY id DESC LIMIT ?", userId, Math.max(1, maxHistory)).reversed();
		List<ChatMessage> messages = new ArrayList<>();
		// The summary derives from user text, so it is passed as conversation data rather than as system instructions.
		checkpoint(userId).ifPresent(message -> messages.add(new ChatMessage("user",
				"[Summary of our earlier conversation, for reference only]\n" + message.content())));
		recent.stream().dropWhile(message -> message.type() != MessageType.USER)
				.forEach(message -> messages.add(new ChatMessage(role(message.type()), message.content())));
		return List.copyOf(messages);
	}

	private Optional<StoredMessage> checkpoint(String userId) {
		return stored("""
				SELECT id, message_type, content FROM chat_messages
				WHERE user_id = ? AND message_type = 'CHECKPOINT' AND archived_at IS NULL
				ORDER BY id DESC LIMIT 1""", userId).stream().findFirst();
	}

	private List<StoredMessage> stored(String sql, Object... arguments) {
		return jdbc.query(sql, (rs, row) -> new StoredMessage(rs.getLong("id"),
				MessageType.valueOf(rs.getString("message_type")), rs.getString("content")), arguments);
	}

	private long insert(String userId, MessageType type, String content, String flagReason) {
		return insertReturningId("""
				INSERT INTO chat_messages (user_id, message_type, content, flagged, flag_reason)
				VALUES (?, ?, ?, ?, ?)""", userId, type.name(), storable(content), flagReason != null, flagReason);
	}

	private void insertToolMessage(String userId, MessageType type, String content, String name, String callId, Status status,
			String flagReason) {
		jdbc.update("""
				INSERT INTO chat_messages (user_id, message_type, content, status, flagged, flag_reason, tool_name, tool_call_id)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", userId, type.name(), storable(content), status.name(), flagReason != null,
				flagReason, name, callId);
	}

	private long insertReply(String userId, String provider, String model) {
		try {
			return insertReturningId("""
					INSERT INTO chat_messages (user_id, message_type, content, status, provider, model, in_flight_user_id)
					VALUES (?, 'ASSISTANT', '', 'STREAMING', ?, ?, ?)""", userId, provider, model, userId);
		} catch (DuplicateKeyException exception) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Another message is being sent. Please try again");
		}
	}

	private long insertReturningId(String sql, Object... values) {
		var key = new GeneratedKeyHolder();
		jdbc.update(connection -> {
			PreparedStatement statement = connection.prepareStatement(sql, new String[] {"id"});
			for (int index = 0; index < values.length; index++) statement.setObject(index + 1, values[index]);
			return statement;
		}, key);
		return key.getKey().longValue();
	}

	private static String role(MessageType type) {
		return type == MessageType.USER ? "user" : "assistant";
	}

	private static String shorten(String text, int max) {
		String stored = storable(text);
		return stored.length() <= max ? stored : stored.substring(0, max);
	}

	/** PostgreSQL text columns cannot hold NUL characters. */
	private static String storable(String text) {
		return text.replace("\0", "");
	}

	private static void bad(String message) {
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}
}
