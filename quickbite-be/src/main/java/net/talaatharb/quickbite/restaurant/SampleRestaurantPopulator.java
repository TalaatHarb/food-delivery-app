package net.talaatharb.quickbite.restaurant;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@Order(10)
@ConditionalOnProperty(name = "quickbite.populate-test-data", havingValue = "true", matchIfMissing = true)
class SampleRestaurantPopulator implements CommandLineRunner {
	private static final Logger log = LoggerFactory.getLogger(SampleRestaurantPopulator.class);
	private static final String DATA = "data/sample-restaurants.json";
	private static final String DETAILS = "data/sample-restaurant-details.json";

	private final JdbcTemplate jdbc;
	private final JsonMapper json;

	SampleRestaurantPopulator(JdbcTemplate jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	@Transactional
	public void run(String... args) throws IOException {
		List<SampleRestaurant> restaurants;
		try (InputStream input = new ClassPathResource(DATA).getInputStream()) {
			restaurants = json.readValue(input, new TypeReference<List<SampleRestaurant>>() {});
		}
		List<SampleDetails> details;
		try (InputStream input = new ClassPathResource(DETAILS).getInputStream()) {
			details = json.readValue(input, new TypeReference<List<SampleDetails>>() {});
		}
		Map<String, SampleDetails> byId = details.stream().collect(Collectors.toMap(SampleDetails::id, Function.identity()));
		if (byId.size() != restaurants.size() || restaurants.stream().anyMatch(r -> !byId.containsKey(r.id()))) {
			throw new IllegalStateException("Sample restaurant details do not match the catalog");
		}
		int inserted = 0;
		for (SampleRestaurant restaurant : restaurants) {
			SampleDetails detail = byId.get(restaurant.id());
			inserted += jdbc.update("""
					INSERT INTO restaurants (id, name, cuisine, location)
					SELECT ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM restaurants WHERE id = ?)""",
					restaurant.id(), restaurant.name(), restaurant.cuisine(), restaurant.location(), restaurant.id());
			jdbc.update("""
					UPDATE restaurants SET name = ?, cuisine = ?, location = ?, logo_url = ?, description = ?,
					    opening_hours = ?, delivery_minutes_min = ?, delivery_minutes_max = ?, governorate = ?,
					    delivery_fee_minor = ?, tax_basis_points = ?, ordering_enabled = true, sample_data = true
					WHERE id = ?""",
					restaurant.name(), restaurant.cuisine(), restaurant.location(), detail.logoUrl(), detail.description(),
					detail.openingHours(), detail.deliveryMinutesMin(), detail.deliveryMinutesMax(), detail.governorate(),
					detail.deliveryFeeMinor(), detail.taxBasisPoints(), restaurant.id());
			jdbc.update("DELETE FROM restaurant_delivery_areas WHERE restaurant_id = ?", restaurant.id());
			if (detail.deliveryAreas() != null) {
				for (String area : detail.deliveryAreas()) {
					jdbc.update("INSERT INTO restaurant_delivery_areas (restaurant_id, area) VALUES (?, ?)",
							restaurant.id(), area);
				}
			}
			List<String> oldIds = jdbc.queryForList(
					"SELECT id FROM menu_items WHERE restaurant_id = ? AND sample_data = true", String.class, restaurant.id());
			Set<String> newIds = detail.menu().stream().map(SampleMenuItem::id).collect(Collectors.toSet());
			for (SampleMenuItem item : detail.menu()) {
				int updated = jdbc.update("""
						UPDATE menu_items SET name = ?, category = ?, description = ?, price_minor = ?, currency = ?, image_url = ?
						WHERE id = ? AND restaurant_id = ? AND sample_data = true""", item.name(), item.category(),
						item.description(), item.priceMinor(), item.currency(), item.imageUrl(), item.id(), restaurant.id());
				if (updated == 0) jdbc.update("""
						INSERT INTO menu_items (id, restaurant_id, name, category, description, price_minor, currency, image_url, sample_data)
						VALUES (?, ?, ?, ?, ?, ?, ?, ?, true)""", item.id(), restaurant.id(), item.name(), item.category(),
						item.description(), item.priceMinor(), item.currency(), item.imageUrl());
			}
			for (String oldId : oldIds) {
				if (!newIds.contains(oldId)) {
					jdbc.update("DELETE FROM menu_items WHERE restaurant_id = ? AND id = ? AND sample_data = true",
							restaurant.id(), oldId);
				}
			}
		}
		log.info("Refreshed {} sample restaurants ({} inserted)", restaurants.size(), inserted);
	}

	record SampleRestaurant(String id, String name, String cuisine, String location) {}
	record SampleDetails(String id, String logoUrl, String description, String openingHours,
			Integer deliveryMinutesMin, Integer deliveryMinutesMax, String governorate, List<String> deliveryAreas,
			Long deliveryFeeMinor, Integer taxBasisPoints, List<SampleMenuItem> menu) {}
	record SampleMenuItem(String id, String name, String category, String description,
			int priceMinor, String currency, String imageUrl) {}
}
