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

	record HistoryMessage(long id, String role, String content, String status, boolean flagged, Instant createdAt) {}

	/** nextBefore is the cursor for the next older page, or null when there are no older messages. */
	record HistoryPage(List<HistoryMessage> messages, Long nextBefore) {}
}
