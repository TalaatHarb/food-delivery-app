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
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import net.talaatharb.quickbite.assistant.AssistantModels.ChatMessage;
import net.talaatharb.quickbite.assistant.ToolModels.ToolCall;
import net.talaatharb.quickbite.assistant.ToolModels.ToolOutput;
import net.talaatharb.quickbite.assistant.ToolModels.ToolRound;
import net.talaatharb.quickbite.assistant.ToolModels.ToolUse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Streams a completion from the configured model provider (Ollama, OpenAI-compatible or Anthropic). */
@Component
class ModelStreamer {
	private static final Logger log = LoggerFactory.getLogger(ModelStreamer.class);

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

	/** Collects tool calls, which some providers send in fragments identified by an index. */
	private final class PendingCalls {
		private static final class Pending {
			String id = "";
			String name = "";
			JsonNode arguments;
			final StringBuilder text = new StringBuilder();
		}

		private final Map<Integer, Pending> calls = new TreeMap<>();

		Pending at(int index) {
			return calls.computeIfAbsent(index, key -> new Pending());
		}

		int next() {
			return calls.size();
		}

		List<ToolCall> finish() {
			return calls.values().stream().filter(call -> !call.name.isBlank()).map(call -> new ToolCall(
					call.id.isBlank() ? "call_" + UUID.randomUUID() : call.id, call.name, arguments(call))).toList();
		}

		private JsonNode arguments(Pending call) {
			try {
				JsonNode value = !call.text.isEmpty() ? json.readTree(call.text.toString())
						: call.arguments == null ? json.createObjectNode() : call.arguments;
				return value.isObject() ? value : null;
			} catch (JacksonException exception) {
				return null;
			}
		}
	}

	/** Streams text to the consumer and returns the tools the model wants to call. */
	List<ToolCall> stream(JsonNode model, String system, List<ChatMessage> messages, ToolUse tools, Consumer<String> onText)
			throws IOException, InterruptedException, ModelException {
		String provider = model.path("provider").asString("ollama");
		HttpRequest request = switch (provider) {
			case "openai" -> openAi(model, system, messages, tools);
			case "anthropic" -> anthropic(model, system, messages, tools);
			default -> ollama(model, system, messages, tools);
		};
		HttpResponse<java.io.InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
			if (response.statusCode() / 100 != 2) {
				char[] error = new char[2000];
				int length = reader.read(error);
				if (tools.mayCall() && length > 0 && new String(error, 0, length).contains("does not support tools")) {
					log.warn("Assistant model {} does not support tools; answering without them", model.path("model").asString(""));
					return stream(model, system, messages, ToolUse.NONE, onText);
				}
				throw new ModelException("The model provider returned HTTP " + response.statusCode());
			}
			PendingCalls calls = new PendingCalls();
			String line;
			while ((line = reader.readLine()) != null) {
				String text = switch (provider) {
					case "openai" -> openAiText(event(line), calls);
					case "anthropic" -> anthropicText(event(line), calls);
					default -> ollamaText(line.isBlank() ? null : json.readTree(line), calls);
				};
				if (!text.isEmpty()) onText.accept(text);
			}
			return calls.finish();
		}
	}

	private String ollamaText(JsonNode node, PendingCalls calls) throws ModelException {
		if (node == null) return "";
		requireNoError(node);
		for (JsonNode requested : node.path("message").path("tool_calls")) {
			var call = calls.at(calls.next());
			call.id = requested.path("id").asString("");
			call.name = requested.path("function").path("name").asString("");
			call.arguments = requested.path("function").path("arguments");
		}
		return node.path("message").path("content").asString("");
	}

	private JsonNode event(String line) {
		if (!line.startsWith("data:")) return null;
		String data = line.substring(5).strip();
		return data.isEmpty() || data.equals("[DONE]") ? null : json.readTree(data);
	}

	private String openAiText(JsonNode node, PendingCalls calls) throws ModelException {
		if (node == null) return "";
		requireNoError(node);
		JsonNode delta = node.path("choices").path(0).path("delta");
		for (JsonNode fragment : delta.path("tool_calls")) {
			// Some compatible servers send complete calls without an index.
			var call = calls.at(fragment.path("index").asInt(calls.next()));
			if (fragment.path("id").isString()) call.id = fragment.path("id").asString();
			if (fragment.path("function").path("name").isString()) call.name = fragment.path("function").path("name").asString();
			call.text.append(fragment.path("function").path("arguments").asString(""));
		}
		return delta.path("content").asString("");
	}

	private String anthropicText(JsonNode node, PendingCalls calls) throws ModelException {
		if (node == null) return "";
		requireNoError(node);
		JsonNode block = node.path("content_block");
		if ("tool_use".equals(block.path("type").asString(""))) {
			var call = calls.at(node.path("index").asInt(0));
			call.id = block.path("id").asString("");
			call.name = block.path("name").asString("");
			call.arguments = block.path("input");
		}
		JsonNode delta = node.path("delta");
		if ("input_json_delta".equals(delta.path("type").asString(""))) {
			calls.at(node.path("index").asInt(0)).text.append(delta.path("partial_json").asString(""));
		}
		return delta.path("text").asString("");
	}

	private static void requireNoError(JsonNode node) throws ModelException {
		if (node.hasNonNull("error")) throw new ModelException("The model provider reported an error while streaming");
	}

	private HttpRequest ollama(JsonNode model, String system, List<ChatMessage> messages, ToolUse tools) {
		ObjectNode body = json.createObjectNode();
		body.put("model", model.path("model").asString(""));
		body.put("stream", true);
		ArrayNode out = body.putArray("messages");
		conversation(out, system, messages);
		for (ToolRound round : tools.rounds()) {
			ObjectNode assistant = out.addObject().put("role", "assistant").put("content", round.text());
			ArrayNode requested = assistant.putArray("tool_calls");
			for (ToolOutput output : round.outputs()) {
				requested.addObject().putObject("function").put("name", output.call().name()).set("arguments", arguments(output));
			}
			for (ToolOutput output : round.outputs()) {
				out.addObject().put("role", "tool").put("tool_name", output.call().name()).put("content", output.content());
			}
		}
		// Ollama has no tool_choice, so tools are left out when the model must answer.
		if (tools.mayCall()) functions(body, tools);
		ObjectNode options = body.putObject("options");
		options.put("num_predict", model.path("maxOutputTokens").asInt(4096));
		if (model.path("temperature").isNumber()) options.put("temperature", model.path("temperature").asDouble());
		if (model.path("seed").isIntegralNumber()) options.put("seed", model.path("seed").asLong());
		return request(model, base(model, "http://localhost:11434") + "/api/chat", body, "OLLAMA_API_KEY")
				.build();
	}

	private HttpRequest openAi(JsonNode model, String system, List<ChatMessage> messages, ToolUse tools) {
		ObjectNode body = json.createObjectNode();
		body.put("model", model.path("model").asString(""));
		body.put("stream", true);
		body.put("max_tokens", model.path("maxOutputTokens").asInt(4096));
		if (model.path("temperature").isNumber()) body.put("temperature", model.path("temperature").asDouble());
		if (model.path("seed").isIntegralNumber()) body.put("seed", model.path("seed").asLong());
		ArrayNode out = body.putArray("messages");
		conversation(out, system, messages);
		for (ToolRound round : tools.rounds()) {
			ObjectNode assistant = out.addObject().put("role", "assistant");
			assistant.put("content", round.text().isEmpty() ? null : round.text());
			ArrayNode requested = assistant.putArray("tool_calls");
			for (ToolOutput output : round.outputs()) {
				requested.addObject().put("id", output.call().id()).put("type", "function").putObject("function")
						.put("name", output.call().name()).put("arguments", arguments(output).toString());
			}
			for (ToolOutput output : round.outputs()) {
				out.addObject().put("role", "tool").put("tool_call_id", output.call().id()).put("content", output.content());
			}
		}
		if (!tools.offered().isEmpty()) {
			functions(body, tools);
			if (!tools.mayCall()) body.put("tool_choice", "none");
		}
		return request(model, base(model, "https://api.openai.com/v1") + "/chat/completions", body, "OPENAI_API_KEY")
				.build();
	}

	private HttpRequest anthropic(JsonNode model, String system, List<ChatMessage> messages, ToolUse tools) {
		ObjectNode body = json.createObjectNode();
		body.put("model", model.path("model").asString(""));
		body.put("stream", true);
		body.put("max_tokens", model.path("maxOutputTokens").asInt(4096));
		body.put("system", system);
		if (model.path("temperature").isNumber()) body.put("temperature", model.path("temperature").asDouble());
		ArrayNode out = body.putArray("messages");
		conversation(out, null, messages);
		for (ToolRound round : tools.rounds()) {
			ArrayNode requested = out.addObject().put("role", "assistant").putArray("content");
			if (!round.text().isBlank()) requested.addObject().put("type", "text").put("text", round.text());
			ArrayNode results = out.addObject().put("role", "user").putArray("content");
			for (ToolOutput output : round.outputs()) {
				requested.addObject().put("type", "tool_use").put("id", output.call().id()).put("name", output.call().name())
						.set("input", arguments(output));
				results.addObject().put("type", "tool_result").put("tool_use_id", output.call().id())
						.put("content", output.content()).put("is_error", !output.success());
			}
		}
		if (!tools.offered().isEmpty()) {
			ArrayNode definitions = body.putArray("tools");
			for (AssistantTool tool : tools.offered()) {
				definitions.addObject().put("name", tool.name()).put("description", tool.description())
						.set("input_schema", schema(tool));
			}
			if (!tools.mayCall()) body.putObject("tool_choice").put("type", "none");
		}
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

	private void functions(ObjectNode body, ToolUse tools) {
		ArrayNode definitions = body.putArray("tools");
		for (AssistantTool tool : tools.offered()) {
			definitions.addObject().put("type", "function").putObject("function").put("name", tool.name())
					.put("description", tool.description()).set("parameters", schema(tool));
		}
	}

	private ObjectNode schema(AssistantTool tool) {
		ObjectNode schema = json.createObjectNode().put("type", "object");
		ObjectNode properties = schema.putObject("properties");
		ArrayNode required = schema.putArray("required");
		for (AssistantTool.Parameter parameter : tool.parameters()) {
			properties.putObject(parameter.name()).put("type", parameter.type()).put("description", parameter.description());
			if (parameter.required()) required.add(parameter.name());
		}
		return schema;
	}

	private JsonNode arguments(ToolOutput output) {
		return output.call().arguments() == null ? json.createObjectNode() : output.call().arguments();
	}

	private static void conversation(ArrayNode out, String system, List<ChatMessage> messages) {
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
