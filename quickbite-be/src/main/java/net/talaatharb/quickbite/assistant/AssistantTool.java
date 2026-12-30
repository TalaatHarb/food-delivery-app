package net.talaatharb.quickbite.assistant;

import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * A capability the model may call. Tools run without asking the user, so they must only read data. Arguments come
 * from the model and are untrusted; the user ID comes from the access token and is null for guests.
 */
interface AssistantTool {
	/** type is a JSON Schema type such as string or integer. */
	record Parameter(String name, String type, String description, boolean required) {
		static Parameter optional(String name, String description) {
			return new Parameter(name, "string", description, false);
		}
	}

	/** A failure whose message is safe and useful for the model. */
	class ToolException extends RuntimeException {
		ToolException(String message) {
			super(message);
		}
	}

	int MAX_TEXT = 200;

	String name();

	String description();

	List<Parameter> parameters();

	/** Returns a value that is sent to the model as JSON. */
	Object run(JsonNode arguments, String userId);

	static String text(JsonNode arguments, String name) {
		String value = arguments.path(name).asString("").strip();
		if (value.length() > MAX_TEXT) throw new ToolException(name + " must be at most " + MAX_TEXT + " characters");
		return value;
	}
}
