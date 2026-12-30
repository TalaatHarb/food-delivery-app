package net.talaatharb.quickbite.assistant;

import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

@Component
class CurrentTimeTool implements AssistantTool {
	private final ZoneId defaultZone;

	CurrentTimeTool(@Value("${quickbite.time-zone:Africa/Cairo}") ZoneId defaultZone) {
		this.defaultZone = defaultZone;
	}

	@Override
	public String name() {
		return "current_time";
	}

	@Override
	public String description() {
		return "Returns the current date, day of the week and time.";
	}

	@Override
	public List<Parameter> parameters() {
		return List.of(Parameter.optional("timeZone", "IANA time zone such as Europe/London. Leave it out for local time ("
				+ defaultZone + ")."));
	}

	@Override
	public Object run(JsonNode arguments, String userId) {
		String requested = AssistantTool.text(arguments, "timeZone");
		ZoneId zone;
		try {
			zone = requested.isEmpty() ? defaultZone : ZoneId.of(requested);
		} catch (DateTimeException exception) {
			throw new ToolException("Unknown time zone. Use an IANA name such as Europe/London.");
		}
		OffsetDateTime now = OffsetDateTime.now(zone).truncatedTo(ChronoUnit.SECONDS);
		return Map.of("dateTime", now.toString(), "timeZone", zone.getId(),
				"dayOfWeek", now.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
	}
}
