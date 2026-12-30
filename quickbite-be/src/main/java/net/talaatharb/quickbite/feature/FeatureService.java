package net.talaatharb.quickbite.feature;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FeatureService {
	public static final String AI_ASSISTANT = "AI_ASSISTANT";
	private static final Pattern NAME = Pattern.compile("[A-Z][A-Z0-9_]{0,99}");

	private final JdbcTemplate jdbc;

	FeatureService(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public Map<String, Boolean> all() {
		Map<String, Boolean> flags = new java.util.TreeMap<>();
		jdbc.query("SELECT name, enabled FROM feature_flags", rs -> {
			flags.put(rs.getString("name"), rs.getBoolean("enabled"));
		});
		return flags;
	}

	public boolean isEnabled(String name) {
		List<Boolean> rows = jdbc.query("SELECT enabled FROM feature_flags WHERE name = ?",
				(rs, row) -> rs.getBoolean(1), name);
		return !rows.isEmpty() && rows.getFirst();
	}

	FeatureModels.Flag get(String name) {
		List<FeatureModels.Flag> rows = jdbc.query("SELECT name, enabled FROM feature_flags WHERE name = ?",
				(rs, row) -> new FeatureModels.Flag(rs.getString(1), rs.getBoolean(2)), name);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Feature flag not found");
		return rows.getFirst();
	}

	FeatureModels.Flag create(String name, boolean enabled) {
		if (name == null || !NAME.matcher(name).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Feature flag names use 1-100 uppercase letters, digits and underscores, starting with a letter");
		}
		try {
			jdbc.update("INSERT INTO feature_flags (name, enabled) VALUES (?, ?)", name, enabled);
		} catch (DuplicateKeyException exception) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Feature flag already exists");
		}
		return new FeatureModels.Flag(name, enabled);
	}

	FeatureModels.Flag set(String name, boolean enabled) {
		int updated = jdbc.update("UPDATE feature_flags SET enabled = ?, updated_at = CURRENT_TIMESTAMP WHERE name = ?",
				enabled, name);
		if (updated == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Feature flag not found");
		return new FeatureModels.Flag(name, enabled);
	}
}
