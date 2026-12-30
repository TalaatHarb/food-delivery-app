package net.talaatharb.quickbite.assistant;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import net.talaatharb.quickbite.assistant.AssistantModels.ChatMessage;
import net.talaatharb.quickbite.feature.FeatureService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
class AssistantChatService {
	private static final Logger log = LoggerFactory.getLogger(AssistantChatService.class);
	private static final Set<String> ROLES = Set.of("user", "assistant");
	private static final int MAX_MESSAGES = 200;

	private final AssistantSettingsService settings;
	private final FeatureService features;
	private final ModelStreamer streamer;
	private final ObjectMapper json;

	AssistantChatService(AssistantSettingsService settings, FeatureService features, ModelStreamer streamer,
			ObjectMapper json) {
		this.settings = settings;
		this.features = features;
		this.streamer = streamer;
		this.json = json;
	}

	/** Validates the request synchronously, then streams the reply as server-sent events. */
	SseEmitter chat(List<ChatMessage> messages) {
		if (!features.isEnabled(FeatureService.AI_ASSISTANT)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The AI assistant is not enabled");
		}
		JsonNode effective = settings.effective();
		List<ChatMessage> history = prepare(messages, effective);
		String system = systemPrompt(effective, history);
		JsonNode model = effective.path("model");
		SseEmitter emitter = new SseEmitter(Math.max(1, model.path("requestTimeoutSeconds").asLong(180)) * 1000 + 5000);
		Thread.ofVirtual().name("assistant-chat").start(() -> run(emitter, model, system, history));
		return emitter;
	}

	private void run(SseEmitter emitter, JsonNode model, String system, List<ChatMessage> history) {
		try {
			streamer.stream(model, system, history, text -> send(emitter, "delta", json.createObjectNode().put("text", text)));
			send(emitter, "done", json.createObjectNode());
			emitter.complete();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			emitter.completeWithError(exception);
		} catch (Exception exception) {
			log.warn("Assistant model request failed: {}", exception.getClass().getSimpleName());
			try {
				send(emitter, "error", json.createObjectNode().put("message", "The assistant is unavailable right now. Please try again."));
				emitter.complete();
			} catch (RuntimeException ignored) {
				emitter.completeWithError(exception);
			}
		}
	}

	private void send(SseEmitter emitter, String event, JsonNode data) {
		try {
			emitter.send(SseEmitter.event().name(event).data(data.toString(), org.springframework.http.MediaType.APPLICATION_JSON));
		} catch (java.io.IOException exception) {
			throw new IllegalStateException("The client disconnected", exception);
		}
	}

	List<ChatMessage> prepare(List<ChatMessage> messages, JsonNode effective) {
		if (messages == null || messages.isEmpty()) bad("At least one message is required");
		if (messages.size() > MAX_MESSAGES) bad("Too many messages");
		List<ChatMessage> cleaned = new ArrayList<>();
		for (ChatMessage message : messages) {
			if (message == null || message.role() == null || !ROLES.contains(message.role())) {
				bad("Message roles must be 'user' or 'assistant'");
			}
			if (message.content() == null || message.content().isBlank()) bad("Messages cannot be empty");
			cleaned.add(new ChatMessage(message.role(), message.content()));
		}
		if (!"user".equals(cleaned.getLast().role())) bad("The last message must come from the user");
		JsonNode guardrails = effective.path("guardrails");
		if (guardrails.path("enabled").asBoolean(true)) {
			int max = guardrails.path("maxInputChars").asInt(8000);
			if (cleaned.getLast().content().length() > max) bad("The message is longer than " + max + " characters");
			String lower = cleaned.getLast().content().toLowerCase(Locale.ROOT);
			for (JsonNode term : guardrails.path("blockedTerms")) {
				String blocked = term.asString("").strip().toLowerCase(Locale.ROOT);
				if (!blocked.isEmpty() && lower.contains(blocked)) bad("The message contains a blocked term");
			}
		}
		int keep = Math.max(1, effective.path("context").path("maxHistoryMessages").asInt(20));
		return List.copyOf(cleaned.subList(Math.max(0, cleaned.size() - keep), cleaned.size()));
	}

	String systemPrompt(JsonNode effective, List<ChatMessage> history) {
		String template = effective.path("systemPrompt").path("template").asString("");
		String prompt = template
				.replace("{{date}}", LocalDate.now().toString())
				.replace("{{time}}", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
				.replace("{{model}}", effective.path("model").path("model").asString(""));
		StringBuilder out = new StringBuilder(prompt);
		String pinned = effective.path("context").path("pinnedContext").asString("").strip();
		if (!pinned.isEmpty()) out.append("\n\n").append(pinned);
		String last = history.getLast().content().toLowerCase(Locale.ROOT);
		for (JsonNode skill : effective.path("skills")) {
			if (!skill.path("enabled").asBoolean(true)) continue;
			for (JsonNode trigger : skill.path("triggers")) {
				String word = trigger.asString("").strip().toLowerCase(Locale.ROOT);
				if (!word.isEmpty() && last.contains(word)) {
					out.append("\n\nSkill ").append(skill.path("name").asString("")).append(": ")
							.append(skill.path("instructions").asString(""));
					break;
				}
			}
		}
		return out.toString();
	}

	private static void bad(String message) {
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}
}
