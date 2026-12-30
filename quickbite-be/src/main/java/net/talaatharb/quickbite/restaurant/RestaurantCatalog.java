package net.talaatharb.quickbite.restaurant;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

/** Read-only access to public restaurant and menu data for this module's API and for other modules. */
@Service
public class RestaurantCatalog {
	public record Restaurant(String id, String name, String cuisine, String location, String logoUrl, boolean sampleData) {}
	public record RestaurantDetails(String id, String name, String cuisine, String location, String logoUrl, String description,
			String openingHours, Integer deliveryMinutesMin, Integer deliveryMinutesMax, boolean sampleData,
			boolean orderingEnabled, List<MenuItem> menu) {}
	public record MenuItem(String id, String name, String category, String description, int priceMinor, String currency,
			String imageUrl) {}
	public record Matches(List<Restaurant> items, long total) {}

	/** Every non-empty value must match. The dish matches a menu item's name or category, and the cuisine matches those too. */
	public record Filter(String name, String cuisine, String location, String dish) {}

	private static final String ON_MENU = """
			EXISTS (SELECT 1 FROM menu_items WHERE menu_items.restaurant_id = restaurants.id
			AND (lower(menu_items.name) LIKE ? ESCAPE '!' OR lower(menu_items.category) LIKE ? ESCAPE '!'))""";
	private static final String SUMMARY = "SELECT id, name, cuisine, location, logo_url, logo_object_key, sample_data FROM restaurants";
	private static final RowMapper<Restaurant> SUMMARY_ROW = (rs, row) -> new Restaurant(rs.getString("id"), rs.getString("name"),
			rs.getString("cuisine"), rs.getString("location"), imageUrl(rs.getString("logo_object_key"), rs.getString("logo_url"),
					"/api/restaurants/" + segment(rs.getString("id")) + "/logo"), rs.getBoolean("sample_data"));

	private final JdbcTemplate jdbc;

	RestaurantCatalog(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Restaurants whose name, cuisine or location contains the text. */
	Matches search(String text, int size, long offset) {
		String pattern = pattern(text);
		return query(" WHERE lower(name) LIKE ? ESCAPE '!' OR lower(cuisine) LIKE ? ESCAPE '!' OR lower(location) LIKE ? ESCAPE '!'",
				List.of(pattern, pattern, pattern), size, offset);
	}

	public Matches find(Filter filter, int size) {
		StringBuilder where = new StringBuilder(" WHERE 1 = 1");
		List<Object> values = new ArrayList<>();
		if (!filter.name().isBlank()) {
			where.append(" AND lower(name) LIKE ? ESCAPE '!'");
			values.add(pattern(filter.name()));
		}
		if (!filter.cuisine().isBlank()) {
			where.append(" AND (lower(cuisine) LIKE ? ESCAPE '!' OR ").append(ON_MENU).append(')');
			for (int index = 0; index < 3; index++) values.add(pattern(filter.cuisine()));
		}
		if (!filter.location().isBlank()) {
			where.append(" AND (lower(location) LIKE ? ESCAPE '!' OR lower(governorate) LIKE ? ESCAPE '!')");
			values.add(pattern(filter.location()));
			values.add(pattern(filter.location()));
		}
		if (!filter.dish().isBlank()) {
			where.append(" AND ").append(ON_MENU);
			values.add(pattern(filter.dish()));
			values.add(pattern(filter.dish()));
		}
		return query(where.toString(), values, size, 0);
	}

	public Optional<RestaurantDetails> details(String id) {
		var rows = jdbc.query("""
				SELECT id, name, cuisine, location, logo_url, logo_object_key, description, opening_hours,
				       delivery_minutes_min, delivery_minutes_max, sample_data, ordering_enabled
				FROM restaurants WHERE id = ?""",
				(rs, row) -> new RestaurantDetails(rs.getString("id"), rs.getString("name"), rs.getString("cuisine"),
						rs.getString("location"), imageUrl(rs.getString("logo_object_key"), rs.getString("logo_url"),
								"/api/restaurants/" + segment(rs.getString("id")) + "/logo"), rs.getString("description"),
						rs.getString("opening_hours"), (Integer) rs.getObject("delivery_minutes_min"),
						(Integer) rs.getObject("delivery_minutes_max"), rs.getBoolean("sample_data"),
						rs.getBoolean("ordering_enabled"), menu(rs.getString("id"))), id);
		return rows.stream().findFirst();
	}

	private List<MenuItem> menu(String id) {
		return jdbc.query("""
				SELECT id, name, category, description, price_minor, currency, image_url, image_object_key
				FROM menu_items WHERE restaurant_id = ? ORDER BY category, name, id""",
				(rs, row) -> new MenuItem(rs.getString("id"), rs.getString("name"), rs.getString("category"),
						rs.getString("description"), rs.getInt("price_minor"), rs.getString("currency"),
						imageUrl(rs.getString("image_object_key"), rs.getString("image_url"),
								"/api/restaurants/" + segment(id) + "/menu/" + segment(rs.getString("id")) + "/image")), id);
	}

	private Matches query(String where, List<Object> values, int size, long offset) {
		Long total = jdbc.queryForObject("SELECT count(*) FROM restaurants" + where, Long.class, values.toArray());
		List<Object> paged = new ArrayList<>(values);
		paged.add(size);
		paged.add(offset);
		return new Matches(jdbc.query(SUMMARY + where + " ORDER BY lower(name), id LIMIT ? OFFSET ?", SUMMARY_ROW, paged.toArray()), total);
	}

	private static String pattern(String text) {
		return "%" + text.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
	}

	private static String imageUrl(String key, String legacyUrl, String path) {
		return key != null && !key.isBlank() ? path : legacyUrl;
	}

	private static String segment(String value) {
		return UriUtils.encodePathSegment(value, StandardCharsets.UTF_8);
	}
}
