package net.talaatharb.quickbite.restaurant;

import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriUtils;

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
				"SELECT id, name, cuisine, location, logo_url, logo_object_key, sample_data FROM restaurants" + filter + " ORDER BY lower(name), id LIMIT ? OFFSET ?",
				(rs, row) -> new Restaurant(rs.getString("id"), rs.getString("name"), rs.getString("cuisine"),
						rs.getString("location"), imageUrl(rs.getString("logo_object_key"), rs.getString("logo_url"),
								"/api/restaurants/" + segment(rs.getString("id")) + "/logo"), rs.getBoolean("sample_data")),
				pattern, pattern, pattern, size, (long) page * size);
		long count = total.longValue();
		return new RestaurantPage(items, page, (count + size - 1) / size, count);
	}

	@GetMapping("/{id}")
	RestaurantDetails details(@PathVariable String id) {
		var rows = jdbc.query("""
				SELECT id, name, cuisine, location, logo_url, logo_object_key, description, opening_hours,
				       delivery_minutes_min, delivery_minutes_max, sample_data, ordering_enabled
				FROM restaurants WHERE id = ?""",
				(rs, row) -> new RestaurantDetails(rs.getString("id"), rs.getString("name"), rs.getString("cuisine"),
						rs.getString("location"), imageUrl(rs.getString("logo_object_key"), rs.getString("logo_url"),
								"/api/restaurants/" + segment(rs.getString("id")) + "/logo"), rs.getString("description"),
						rs.getString("opening_hours"), (Integer) rs.getObject("delivery_minutes_min"),
						(Integer) rs.getObject("delivery_minutes_max"), rs.getBoolean("sample_data"),
						rs.getBoolean("ordering_enabled"), List.of()), id);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurant not found");
		var restaurant = rows.getFirst();
		var menu = jdbc.query("""
				SELECT id, name, category, description, price_minor, currency, image_url, image_object_key
				FROM menu_items WHERE restaurant_id = ? ORDER BY category, name, id""",
				(rs, row) -> new MenuItem(rs.getString("id"), rs.getString("name"), rs.getString("category"),
						rs.getString("description"), rs.getInt("price_minor"), rs.getString("currency"),
						imageUrl(rs.getString("image_object_key"), rs.getString("image_url"),
								"/api/restaurants/" + segment(id) + "/menu/" + segment(rs.getString("id")) + "/image")), id);
		return new RestaurantDetails(restaurant.id(), restaurant.name(), restaurant.cuisine(), restaurant.location(),
				restaurant.logoUrl(), restaurant.description(), restaurant.openingHours(), restaurant.deliveryMinutesMin(),
				restaurant.deliveryMinutesMax(), restaurant.sampleData(), restaurant.orderingEnabled(), menu);
	}

	private static String imageUrl(String key, String legacyUrl, String path) {
		return key != null && !key.isBlank() ? path : legacyUrl;
	}

	private static String segment(String value) {
		return UriUtils.encodePathSegment(value, StandardCharsets.UTF_8);
	}

	record Restaurant(String id, String name, String cuisine, String location, String logoUrl, boolean sampleData) {}
	record RestaurantPage(List<Restaurant> items, int page, long totalPages, long totalElements) {}
	record RestaurantDetails(String id, String name, String cuisine, String location, String logoUrl, String description,
			String openingHours, Integer deliveryMinutesMin, Integer deliveryMinutesMax, boolean sampleData,
			boolean orderingEnabled, List<MenuItem> menu) {}
	record MenuItem(String id, String name, String category, String description, int priceMinor, String currency, String imageUrl) {}
}
