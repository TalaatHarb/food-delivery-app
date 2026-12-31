package net.talaatharb.quickbite.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Stores the AI assistant harness configuration as one JSON document and exposes it to other modules. */
@Service
public class AssistantSettingsService {
	public record StoredSettings(long version, Instant updatedAt, JsonNode settings) {}

	static final Set<String> PROVIDERS = Set.of("ollama", "openai", "anthropic");
	private static final String DEFAULTS = "data/default-assistant-settings.json";

	private final JdbcTemplate jdbc;
	private final ObjectMapper json;
	private final ObjectNode defaults;

	AssistantSettingsService(JdbcTemplate jdbc, ObjectMapper json) throws IOException {
		this.jdbc = jdbc;
		this.json = json;
		try (InputStream input = new ClassPathResource(DEFAULTS).getInputStream()) {
			this.defaults = (ObjectNode) json.readTree(input);
		}
	}

	/** The stored document exactly as saved by an administrator. Until the first save (version 1) the current defaults apply. */
	@Transactional
	public StoredSettings stored() {
		jdbc.update("""
				INSERT INTO ai_assistant_settings (id, settings_json, version)
				SELECT 1, ?, 1 WHERE NOT EXISTS (SELECT 1 FROM ai_assistant_settings WHERE id = 1)""",
				defaults.toString());
		return jdbc.query("SELECT settings_json, version, updated_at FROM ai_assistant_settings WHERE id = 1",
				(rs, row) -> new StoredSettings(rs.getLong("version"),
						rs.getTimestamp("updated_at").toInstant(),
						rs.getLong("version") == 1 ? defaults.deepCopy() : json.readTree(rs.getString("settings_json")))).getFirst();
	}

	/** The stored document layered over the defaults so newly added options always have a value. */
	public JsonNode effective() {
		return merge(defaults.deepCopy(), stored().settings());
	}

	/** Version metadata of the stored document together with its effective (default-filled) content. */
	public StoredSettings current() {
		StoredSettings stored = stored();
		return new StoredSettings(stored.version(), stored.updatedAt(), merge(defaults.deepCopy(), stored.settings()));
	}

	@Transactional
	public StoredSettings update(JsonNode settings, Long expectedVersion, String changedBy) {
		validate(settings);
		StoredSettings current = stored();
		if (expectedVersion != null && expectedVersion != current.version()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"The settings changed since they were loaded; reload and try again");
		}
		long next = current.version() + 1;
		int updated = jdbc.update("""
				UPDATE ai_assistant_settings SET settings_json = ?, version = ?, updated_at = CURRENT_TIMESTAMP
				WHERE id = 1 AND version = ?""", settings.toString(), next, current.version());
		if (updated == 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"The settings changed since they were loaded; reload and try again");
		}
		jdbc.update("INSERT INTO ai_assistant_settings_history (version, settings_json, changed_by) VALUES (?, ?, ?)",
				next, settings.toString(), changedBy);
		return current();
	}

	List<Long> historyVersions() {
		return jdbc.queryForList("SELECT version FROM ai_assistant_settings_history ORDER BY id", Long.class);
	}

	static void validate(JsonNode settings) {
		if (settings == null || !settings.isObject()) bad("Settings must be a JSON object");
		for (var entry : settings.properties()) {
			if ("skills".equals(entry.getKey())) {
				if (!entry.getValue().isArray()) bad("Settings section 'skills' must be a list");
				for (JsonNode skill : entry.getValue()) {
					if (!skill.isObject() || skill.path("name").asString("").isBlank()) bad("Every skill needs a name");
				}
			} else if (!entry.getValue().isObject()) bad("Settings section '" + entry.getKey() + "' must be an object");
		}
		JsonNode model = settings.path("model");
		String provider = model.path("provider").asString("ollama");
		if (!PROVIDERS.contains(provider)) bad("Model provider must be one of " + PROVIDERS.stream().sorted().toList());
		String baseUrl = model.path("baseUrl").asString("");
		if (!baseUrl.isBlank() && !baseUrl.matches("(?i)https?://[^\\s]+")) bad("Model base URL must be an http(s) URL");
		integer(model, "requestTimeoutSeconds", 1, 3600);
		integer(model, "maxOutputTokens", 1, 1_000_000);
		integer(model, "contextWindowTokens", 0, 10_000_000);
		JsonNode temperature = model.path("temperature");
		if (!temperature.isMissingNode() && !temperature.isNull()) {
			double max = "anthropic".equals(provider) ? 1 : "openai".equals(provider) ? 2 : 100;
			if (!temperature.isNumber() || temperature.asDouble() < 0 || temperature.asDouble() > max) {
				bad("Temperature for " + provider + " must be between 0 and " + max + ", or empty");
			}
		}
		JsonNode seed = model.path("seed");
		if (!seed.isMissingNode() && !seed.isNull() && !seed.canConvertToLong()) bad("Seed must be an integer, or empty");
		integer(settings.path("context"), "maxHistoryMessages", 1, 200);
		integer(settings.path("guardrails"), "maxInputChars", 1, 1_000_000);
		JsonNode tools = settings.path("tools");
		if (!tools.path("toolsEnabled").isMissingNode() && !tools.path("toolsEnabled").isBoolean()) bad("toolsEnabled must be true or false");
		names(tools, "disabledTools");
		names(settings.path("approval"), "alwaysAllowedTools");
		integer(tools, "maxToolOutputChars", 100, 100_000);
		JsonNode loop = settings.path("agentLoop");
		integer(loop, "maxIterations", 1, 25);
		integer(loop, "maxToolCalls", 0, 50);
		integer(loop, "maxDurationSeconds", 1, 900);
		integer(loop, "maxIdenticalToolCalls", 1, 5);
		integer(loop, "maxConsecutiveErrors", 1, 5);
		oneOf(settings.path("reply"), "mode", Set.of("TEXT", "AGENTIC_UI"));
		oneOf(settings.path("approval"), "policy", Set.of("NEVER", "RISKY_TOOLS", "ALL_TOOLS"));
		oneOf(settings.path("memory"), "backend", Set.of("MARKDOWN", "MAPDB"));
		oneOf(settings.path("rag"), "embedder", Set.of("OLLAMA", "OPENAI", "BUILT_IN"));
	}

	private static void integer(JsonNode section, String field, long min, long max) {
		JsonNode value = section.path(field);
		if (value.isMissingNode()) return;
		if (!value.canConvertToLong() || !value.isIntegralNumber() || value.asLong() < min || value.asLong() > max) {
			bad(field + " must be a whole number between " + min + " and " + max);
		}
	}

	private static void names(JsonNode section, String field) {
		JsonNode value = section.path(field);
		if (value.isMissingNode()) return;
		if (!value.isArray()) bad(field + " must be a list");
		for (JsonNode name : value) if (!name.isString()) bad(field + " must contain only names");
	}

	private static void oneOf(JsonNode section, String field, Set<String> allowed) {
		JsonNode value = section.path(field);
		if (value.isMissingNode()) return;
		if (!value.isString() || !allowed.contains(value.asString())) bad(field + " must be one of " + allowed.stream().sorted().toList());
	}

	private static void bad(String message) {
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

	private static ObjectNode merge(ObjectNode base, JsonNode override) {
		for (var entry : override.properties()) {
			JsonNode existing = base.get(entry.getKey());
			if (existing instanceof ObjectNode target && entry.getValue().isObject()) {
				merge(target, entry.getValue());
			} else {
				base.set(entry.getKey(), entry.getValue());
			}
		}
		return base;
	}
}
