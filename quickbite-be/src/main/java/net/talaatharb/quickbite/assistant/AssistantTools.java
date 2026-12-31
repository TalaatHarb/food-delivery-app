package net.talaatharb.quickbite.assistant;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Knows every built-in tool and decides which ones the settings allow. */
@Component
class AssistantTools {
	private final List<AssistantTool> tools;
	private final ObjectMapper json;

	AssistantTools(List<AssistantTool> tools, ObjectMapper json) {
		this.tools = tools;
		this.json = json;
	}

	/** Starts tool use for one reply. */
	ToolSession open(JsonNode settings, String userId) {
		return new ToolSession(allowed(settings), settings, userId, json);
	}

	private List<AssistantTool> allowed(JsonNode settings) {
		if (!settings.path("tools").path("toolsEnabled").asBoolean(true)) return List.of();
		Set<String> disabled = names(settings.path("tools").path("disabledTools"));
		// Users cannot approve calls yet, so tools that would need approval are withheld. Every tool is read-only,
		// which means that only the ALL_TOOLS policy requires approval.
		boolean approvalNeeded = "ALL_TOOLS".equals(settings.path("approval").path("policy").asString(""));
		Set<String> approved = names(settings.path("approval").path("alwaysAllowedTools"));
		return tools.stream().filter(tool -> !disabled.contains(tool.name()))
				.filter(tool -> !approvalNeeded || approved.contains(tool.name())).toList();
	}

	private static Set<String> names(JsonNode list) {
		Set<String> names = new HashSet<>();
		for (JsonNode name : list) names.add(name.asString("").strip());
		return names;
	}
}
