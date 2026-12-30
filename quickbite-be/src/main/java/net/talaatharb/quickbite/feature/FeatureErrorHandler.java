package net.talaatharb.quickbite.feature;

import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = FeatureController.class)
class FeatureErrorHandler {
	@ExceptionHandler(ResponseStatusException.class)
	ResponseEntity<ProblemDetail> handle(ResponseStatusException exception) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(exception.getStatusCode(), exception.getReason());
		return ResponseEntity.status(exception.getStatusCode()).body(body);
	}
}
