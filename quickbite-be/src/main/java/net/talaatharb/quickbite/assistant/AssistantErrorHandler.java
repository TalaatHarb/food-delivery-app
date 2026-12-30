package net.talaatharb.quickbite.assistant;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = AssistantController.class)
class AssistantErrorHandler {
	@ExceptionHandler(ResponseStatusException.class)
	ResponseEntity<ProblemDetail> handle(ResponseStatusException exception) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(exception.getStatusCode(), exception.getReason());
		if (exception instanceof AssistantGuardrails.FlaggedMessageException) body.setProperty("flagged", true);
		return ResponseEntity.status(exception.getStatusCode()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
	}
}
