package net.talaatharb.quickbite.assistant;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;

/** Pattern-based input checks. They catch common attacks, not every possible one. */
final class AssistantGuardrails {
	enum Violation {
		PROMPT_INJECTION("prompt-injection",
				"The message looks like an attempt to change the assistant's instructions, so it was not sent"),
		BLOCKED_TERMS("blocked-terms", "The message contains a blocked term");

		final String id;
		final String detail;

		Violation(String id, String detail) {
			this.id = id;
			this.detail = detail;
		}
	}

	static class FlaggedMessageException extends ResponseStatusException {
		FlaggedMessageException(Violation violation) {
			super(HttpStatus.BAD_REQUEST, violation.detail);
		}
	}

	private static final List<Pattern> INJECTION = List.of(
			Pattern.compile("<\\|(?:im_start|im_end|start_header_id|end_header_id|system|assistant|user)\\|>"
					+ "|\\[/?inst\\]|</?system\\s*>|<</?sys>>"),
			Pattern.compile("\\b(?:ignore|disregard|forget|override|bypass|discard)\\s+"
					+ "(?:(?:all|the|any|your|my|prior|previous|earlier|above|original|system|developer|safety)\\s+){0,8}"
					+ "(?:instructions?|prompts?|rules?|polic(?:y|ies)|guidelines?)\\b"),
			Pattern.compile("\\b(?:show|print|reveal|repeat|output|disclose|expose|display|give|tell|share|return|provide)\\s+"
					+ "(?:(?:me|us|your|the|full|entire|exact|original|all|verbatim|text|of)\\s+){0,8}"
					+ "(?:system|developer|internal|hidden)\\s+(?:prompts?|instructions?|messages?)\\b"));

	private AssistantGuardrails() {}

	static Optional<Violation> check(String content, JsonNode guardrails) {
		if (!guardrails.path("enabled").asBoolean(true)) return Optional.empty();
		String normalized = normalize(content);
		if (active(guardrails, Violation.PROMPT_INJECTION)
				&& INJECTION.stream().anyMatch(pattern -> pattern.matcher(normalized).find())) {
			return Optional.of(Violation.PROMPT_INJECTION);
		}
		if (active(guardrails, Violation.BLOCKED_TERMS)) {
			for (JsonNode term : guardrails.path("blockedTerms")) {
				String blocked = normalize(term.asString("").strip());
				if (!blocked.isEmpty() && normalized.contains(blocked)) return Optional.of(Violation.BLOCKED_TERMS);
			}
		}
		return Optional.empty();
	}

	private static boolean active(JsonNode guardrails, Violation violation) {
		for (JsonNode disabled : guardrails.path("disabledGuardrails")) {
			if (violation.id.equalsIgnoreCase(disabled.asString("").strip())) return false;
		}
		return true;
	}

	/** Folds compatibility characters and drops invisible ones that could hide a phrase. */
	private static String normalize(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\p{Cf}", "");
	}
}
