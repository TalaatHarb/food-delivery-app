package net.talaatharb.quickbite.assistant;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import net.talaatharb.quickbite.assistant.AssistantModels.*;

@RestController
class AssistantController {
	private final AssistantSettingsService settings;
	private final AssistantChatService chat;

	AssistantController(AssistantSettingsService settings, AssistantChatService chat) {
		this.settings = settings;
		this.chat = chat;
	}

	@GetMapping("/api/admin/assistant/settings")
	SettingsResponse settings() {
		return response(settings.current());
	}

	@PutMapping("/api/admin/assistant/settings")
	SettingsResponse update(@RequestBody SettingsUpdate request, Authentication authentication) {
		if (request == null) throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Settings are required");
		return response(settings.update(request.settings(), request.expectedVersion(), authentication.getName()));
	}

	@PostMapping(path = "/api/assistant/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	SseEmitter chat(@RequestBody ChatRequest request) {
		return chat.chat(request == null ? null : request.messages());
	}

	private static SettingsResponse response(AssistantSettingsService.StoredSettings stored) {
		return new SettingsResponse(stored.version(), stored.updatedAt(), stored.settings());
	}
}
