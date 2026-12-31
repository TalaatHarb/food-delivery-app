package net.talaatharb.quickbite.assistant;

import java.util.List;

import net.talaatharb.quickbite.assistant.AssistantTool.ClientAction;

import tools.jackson.databind.JsonNode;

final class ToolModels {
	private ToolModels() {}

	/** A call requested by the model; arguments are null when they were not a JSON object. */
	record ToolCall(String id, String name, JsonNode arguments) {}

	/** What the model receives for a call. flagReason is set when a guardrail withheld the real output. */
	record ToolOutput(ToolCall call, boolean success, String content, String flagReason, ClientAction action) {
		ToolOutput(ToolCall call, boolean success, String content, String flagReason) {
			this(call, success, content, flagReason, null);
		}
	}

	/** One model message that called tools, with the text it contained and every result. */
	record ToolRound(String text, List<ToolOutput> outputs) {}

	/** Tools for one model request. When mayCall is false the model has to answer in text. */
	record ToolUse(List<AssistantTool> offered, List<ToolRound> rounds, boolean mayCall) {
		static final ToolUse NONE = new ToolUse(List.of(), List.of(), false);
	}
}
