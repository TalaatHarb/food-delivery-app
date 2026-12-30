package net.talaatharb.quickbite.assistant;

import java.time.Instant;
import java.util.List;

import tools.jackson.databind.JsonNode;

final class AssistantModels {
	private AssistantModels() {}

	record SettingsResponse(long version, Instant updatedAt, JsonNode settings) {}

	record SettingsUpdate(JsonNode settings, Long expectedVersion) {}

	record ChatMessage(String role, String content) {}

	record ChatRequest(List<ChatMessage> messages) {}
}
