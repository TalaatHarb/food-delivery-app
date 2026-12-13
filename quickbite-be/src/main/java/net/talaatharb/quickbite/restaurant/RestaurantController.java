package net.talaatharb.quickbite.restaurant;

import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/restaurants")
class RestaurantController {
	private final JdbcTemplate jdbc;

	RestaurantController(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@GetMapping
	RestaurantPage list(@RequestParam(defaultValue = "") String search,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "9") int size) {
		if (page < 0 || size < 1 || size > 100 || search.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid search or pagination parameters");
		}
		String pattern = "%" + search.strip().toLowerCase(Locale.ROOT)
				.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
		String filter = " WHERE lower(name) LIKE ? ESCAPE '!' OR lower(cuisine) LIKE ? ESCAPE '!' OR lower(location) LIKE ? ESCAPE '!'";
		Long total = jdbc.queryForObject("SELECT count(*) FROM restaurants" + filter, Long.class, pattern, pattern, pattern);
		List<Restaurant> items = jdbc.query(
				"SELECT id, name, cuisine, location FROM restaurants" + filter + " ORDER BY lower(name), id LIMIT ? OFFSET ?",
				(rs, row) -> new Restaurant(rs.getString("id"), rs.getString("name"), rs.getString("cuisine"), rs.getString("location")),
				pattern, pattern, pattern, size, (long) page * size);
		long count = total.longValue();
		return new RestaurantPage(items, page, (count + size - 1) / size, count);
	}

	record Restaurant(String id, String name, String cuisine, String location) {}
	record RestaurantPage(List<Restaurant> items, int page, long totalPages, long totalElements) {}
}
