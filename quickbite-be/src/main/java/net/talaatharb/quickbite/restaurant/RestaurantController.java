package net.talaatharb.quickbite.restaurant;

import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
				"SELECT id, name, cuisine, location, logo_url, sample_data FROM restaurants" + filter + " ORDER BY lower(name), id LIMIT ? OFFSET ?",
				(rs, row) -> new Restaurant(rs.getString("id"), rs.getString("name"), rs.getString("cuisine"),
						rs.getString("location"), rs.getString("logo_url"), rs.getBoolean("sample_data")),
				pattern, pattern, pattern, size, (long) page * size);
		long count = total.longValue();
		return new RestaurantPage(items, page, (count + size - 1) / size, count);
	}

	@GetMapping("/{id}")
	RestaurantDetails details(@PathVariable String id) {
		var rows = jdbc.query("""
				SELECT id, name, cuisine, location, logo_url, description, opening_hours,
				       delivery_minutes_min, delivery_minutes_max, sample_data
				FROM restaurants WHERE id = ?""",
				(rs, row) -> new RestaurantDetails(rs.getString("id"), rs.getString("name"), rs.getString("cuisine"),
						rs.getString("location"), rs.getString("logo_url"), rs.getString("description"),
						rs.getString("opening_hours"), (Integer) rs.getObject("delivery_minutes_min"),
						(Integer) rs.getObject("delivery_minutes_max"), rs.getBoolean("sample_data"), List.of()), id);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurant not found");
		var restaurant = rows.getFirst();
		var menu = jdbc.query("""
				SELECT id, name, category, description, price_minor, currency, image_url
				FROM menu_items WHERE restaurant_id = ? ORDER BY category, name, id""",
				(rs, row) -> new MenuItem(rs.getString("id"), rs.getString("name"), rs.getString("category"),
						rs.getString("description"), rs.getInt("price_minor"), rs.getString("currency"),
						rs.getString("image_url")), id);
		return new RestaurantDetails(restaurant.id(), restaurant.name(), restaurant.cuisine(), restaurant.location(),
				restaurant.logoUrl(), restaurant.description(), restaurant.openingHours(), restaurant.deliveryMinutesMin(),
				restaurant.deliveryMinutesMax(), restaurant.sampleData(), menu);
	}

	record Restaurant(String id, String name, String cuisine, String location, String logoUrl, boolean sampleData) {}
	record RestaurantPage(List<Restaurant> items, int page, long totalPages, long totalElements) {}
	record RestaurantDetails(String id, String name, String cuisine, String location, String logoUrl, String description,
			String openingHours, Integer deliveryMinutesMin, Integer deliveryMinutesMax, boolean sampleData, List<MenuItem> menu) {}
	record MenuItem(String id, String name, String category, String description, int priceMinor, String currency, String imageUrl) {}
}
