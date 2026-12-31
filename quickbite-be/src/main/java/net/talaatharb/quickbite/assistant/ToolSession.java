package net.talaatharb.quickbite.assistant;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.talaatharb.quickbite.assistant.AssistantGuardrails.Violation;
import net.talaatharb.quickbite.assistant.ToolModels.ToolCall;
import net.talaatharb.quickbite.assistant.ToolModels.ToolOutput;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Runs the tools for one reply and enforces the agent-loop limits. Not thread-safe. */
final class ToolSession {
	private static final Logger log = LoggerFactory.getLogger(ToolSession.class);

	private final List<AssistantTool> offered;
	private final JsonNode guardrails;
	private final String userId;
	private final ObjectMapper json;
	private final int maxOutputChars;
	private final int maxModelCalls;
	private final int maxToolCalls;
	private final int maxIdenticalCalls;
	private final int maxErrorsInARow;
	private final int maxSeconds;
	private final long started = System.nanoTime();
	private final Map<String, Integer> timesCalled = new HashMap<>();
	private int modelCalls;
	private int toolCalls;
	private int errorsInARow;

	ToolSession(List<AssistantTool> offered, JsonNode settings, String userId, ObjectMapper json) {
		this.offered = offered;
		this.guardrails = settings.path("guardrails");
		this.userId = userId;
		this.json = json;
		JsonNode loop = settings.path("agentLoop");
		// Settings saved before these limits were validated can be out of range.
		this.maxOutputChars = Math.clamp(settings.path("tools").path("maxToolOutputChars").asInt(8000), 100, 100_000);
		this.maxModelCalls = Math.clamp(loop.path("maxIterations").asInt(8), 1, 25);
		this.maxToolCalls = Math.clamp(loop.path("maxToolCalls").asInt(10), 0, 50);
		this.maxIdenticalCalls = Math.clamp(loop.path("maxIdenticalToolCalls").asInt(2), 1, 5);
		this.maxErrorsInARow = Math.clamp(loop.path("maxConsecutiveErrors").asInt(2), 1, 5);
		this.maxSeconds = Math.clamp(loop.path("maxDurationSeconds").asInt(600), 1, 900);
	}

	List<AssistantTool> offered() {
		return offered;
	}

	boolean offers(String name) {
		return offered.stream().anyMatch(tool -> tool.name().equals(name));
	}

	/** How long tools may be used; zero when there are none. */
	int maxSeconds() {
		return offered.isEmpty() ? 0 : maxSeconds;
	}

	/** Counts a request to the model and says whether it may call tools. The last allowed request has to answer. */
	boolean startModelCall() {
		modelCalls++;
		return !offered.isEmpty() && modelCalls < maxModelCalls && toolCalls < maxToolCalls && errorsInARow < maxErrorsInARow
				&& !outOfTime();
	}

	ToolOutput run(ToolCall call) {
		toolCalls++;
		ToolOutput output = execute(call);
		errorsInARow = output.success() ? 0 : errorsInARow + 1;
		return output;
	}

	private ToolOutput execute(ToolCall call) {
		if (toolCalls > maxToolCalls || outOfTime()) return failure(call, "The tool limit is reached. Answer with what you have.");
		AssistantTool tool = offered.stream().filter(candidate -> candidate.name().equals(call.name())).findFirst().orElse(null);
		if (tool == null) return failure(call, "There is no tool named '" + call.name() + "'.");
		if (call.arguments() == null) return failure(call, "The arguments must be a JSON object.");
		if (timesCalled.merge(call.name() + call.arguments(), 1, Integer::sum) > maxIdenticalCalls) {
			return failure(call, "This exact call was already made. Use its earlier result.");
		}
		String content;
		AssistantTool.ClientAction action = null;
		try {
			Object result = tool.run(call.arguments(), userId);
			if (result instanceof AssistantTool.Proposal proposal) {
				result = proposal.forModel();
				action = proposal.action();
			}
			content = json.writeValueAsString(result);
		} catch (AssistantTool.ToolException exception) {
			return failure(call, exception.getMessage());
		} catch (RuntimeException exception) {
			log.warn("Assistant tool {} failed: {}", tool.name(), exception.getClass().getSimpleName());
			return failure(call, "The tool is unavailable right now.");
		}
		// Tool output is data. Withhold it if it tries to instruct the model.
		if (AssistantGuardrails.check(content, guardrails).filter(Violation.PROMPT_INJECTION::equals).isPresent()) {
			return new ToolOutput(call, false, "Error: a safety check withheld this result.", Violation.PROMPT_INJECTION.id);
		}
		if (content.length() > maxOutputChars) content = content.substring(0, maxOutputChars) + " [output cut]";
		return new ToolOutput(call, true, content, null, action);
	}

	private boolean outOfTime() {
		return System.nanoTime() - started >= maxSeconds * 1_000_000_000L;
	}

	private static ToolOutput failure(ToolCall call, String message) {
		return new ToolOutput(call, false, "Error: " + message, null);
	}
}
