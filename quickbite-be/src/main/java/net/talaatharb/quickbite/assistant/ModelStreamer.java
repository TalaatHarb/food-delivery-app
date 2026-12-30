package net.talaatharb.quickbite.assistant;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

import net.talaatharb.quickbite.assistant.AssistantModels.ChatMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Streams a completion from the configured model provider (Ollama, OpenAI-compatible or Anthropic). */
@Component
class ModelStreamer {
	static class ModelException extends Exception {
		ModelException(String message) {
			super(message);
		}
	}

	private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
	private final ObjectMapper json;

	ModelStreamer(ObjectMapper json) {
		this.json = json;
	}

	void stream(JsonNode model, String system, List<ChatMessage> messages, Consumer<String> onText)
			throws IOException, InterruptedException, ModelException {
		String provider = model.path("provider").asString("ollama");
		HttpRequest request = switch (provider) {
			case "openai" -> openAi(model, system, messages);
			case "anthropic" -> anthropic(model, system, messages);
			default -> ollama(model, system, messages);
		};
		HttpResponse<java.io.InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
			if (response.statusCode() / 100 != 2) throw new ModelException("The model provider returned HTTP " + response.statusCode());
			String line;
			while ((line = reader.readLine()) != null) {
				String text = switch (provider) {
					case "openai" -> sse(line, "choices");
					case "anthropic" -> sse(line, "delta");
					default -> ndjson(line);
				};
				if (text != null && !text.isEmpty()) onText.accept(text);
			}
		}
	}

	private String ndjson(String line) {
		if (line.isBlank()) return null;
		return json.readTree(line).path("message").path("content").asString("");
	}

	private String sse(String line, String kind) {
		if (!line.startsWith("data:")) return null;
		String data = line.substring(5).strip();
		if (data.isEmpty() || data.equals("[DONE]")) return null;
		JsonNode node = json.readTree(data);
		if ("choices".equals(kind)) return node.path("choices").path(0).path("delta").path("content").asString("");
		return node.path("delta").path("text").asString("");
	}

	private HttpRequest ollama(JsonNode model, String system, List<ChatMessage> messages) {
		ObjectNode body = json.createObjectNode();
		body.put("model", model.path("model").asString(""));
		body.put("stream", true);
		conversation(body.putArray("messages"), system, messages);
		ObjectNode options = body.putObject("options");
		options.put("num_predict", model.path("maxOutputTokens").asInt(4096));
		if (model.path("temperature").isNumber()) options.put("temperature", model.path("temperature").asDouble());
		if (model.path("seed").isIntegralNumber()) options.put("seed", model.path("seed").asLong());
		return request(model, base(model, "http://localhost:11434") + "/api/chat", body, "OLLAMA_API_KEY")
				.build();
	}

	private HttpRequest openAi(JsonNode model, String system, List<ChatMessage> messages) {
		ObjectNode body = json.createObjectNode();
		body.put("model", model.path("model").asString(""));
		body.put("stream", true);
		body.put("max_tokens", model.path("maxOutputTokens").asInt(4096));
		if (model.path("temperature").isNumber()) body.put("temperature", model.path("temperature").asDouble());
		if (model.path("seed").isIntegralNumber()) body.put("seed", model.path("seed").asLong());
		conversation(body.putArray("messages"), system, messages);
		return request(model, base(model, "https://api.openai.com/v1") + "/chat/completions", body, "OPENAI_API_KEY")
				.build();
	}

	private HttpRequest anthropic(JsonNode model, String system, List<ChatMessage> messages) {
		ObjectNode body = json.createObjectNode();
		body.put("model", model.path("model").asString(""));
		body.put("stream", true);
		body.put("max_tokens", model.path("maxOutputTokens").asInt(4096));
		body.put("system", system);
		if (model.path("temperature").isNumber()) body.put("temperature", model.path("temperature").asDouble());
		conversation(body.putArray("messages"), null, messages);
		String key = key(model, "ANTHROPIC_API_KEY");
		return HttpRequest.newBuilder(URI.create(base(model, "https://api.anthropic.com") + "/v1/messages"))
				.timeout(timeout(model)).header("Content-Type", "application/json")
				.header("anthropic-version", "2023-06-01").header("x-api-key", key)
				.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
	}

	private HttpRequest.Builder request(JsonNode model, String url, ObjectNode body, String envKey) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(timeout(model))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()));
		String key = key(model, envKey);
		if (!key.isBlank()) builder.header("Authorization", "Bearer " + key);
		return builder;
	}

	private static void conversation(tools.jackson.databind.node.ArrayNode out, String system, List<ChatMessage> messages) {
		if (system != null && !system.isBlank()) out.addObject().put("role", "system").put("content", system);
		for (ChatMessage message : messages) out.addObject().put("role", message.role()).put("content", message.content());
	}

	private static String base(JsonNode model, String fallback) {
		String url = model.path("baseUrl").asString("").strip();
		return (url.isEmpty() ? fallback : url).replaceAll("/+$", "");
	}

	private static String key(JsonNode model, String envKey) {
		String key = model.path("apiKey").asString("").strip();
		if (!key.isEmpty()) return key;
		String env = System.getenv(envKey);
		return env == null ? "" : env;
	}

	private static Duration timeout(JsonNode model) {
		return Duration.ofSeconds(Math.max(1, model.path("requestTimeoutSeconds").asLong(180)));
	}
}
