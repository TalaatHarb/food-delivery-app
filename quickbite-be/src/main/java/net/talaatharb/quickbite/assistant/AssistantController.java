package net.talaatharb.quickbite.assistant;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
	SseEmitter chat(@AuthenticationPrincipal Jwt jwt, @RequestBody ChatRequest request) {
		return chat.chat(jwt == null ? null : userId(jwt), request == null ? null : request.messages());
	}

	@GetMapping("/api/assistant/messages")
	HistoryPage messages(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long before,
			@RequestParam(defaultValue = "30") int size) {
		return chat.history(userId(jwt), before, size);
	}

	private static String userId(Jwt jwt) {
		String subject = jwt.getSubject();
		if (subject == null || subject.isBlank()) {
			throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "The access token has no user ID");
		}
		return subject;
	}

	private static SettingsResponse response(AssistantSettingsService.StoredSettings stored) {
		return new SettingsResponse(stored.version(), stored.updatedAt(), stored.settings());
	}
}
