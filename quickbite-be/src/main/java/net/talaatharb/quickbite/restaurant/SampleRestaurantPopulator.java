package net.talaatharb.quickbite.restaurant;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "quickbite.populate-test-data", havingValue = "true", matchIfMissing = true)
class SampleRestaurantPopulator implements CommandLineRunner {
	private static final Logger log = LoggerFactory.getLogger(SampleRestaurantPopulator.class);
	private static final String DATA = "data/sample-restaurants.json";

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
		int inserted = 0;
		for (SampleRestaurant restaurant : restaurants) {
			inserted += jdbc.update("""
					INSERT INTO restaurants (id, name, cuisine, location)
					SELECT ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM restaurants WHERE id = ?)""",
					restaurant.id(), restaurant.name(), restaurant.cuisine(), restaurant.location(), restaurant.id());
		}
		log.info("Inserted {} of {} sample restaurants", inserted, restaurants.size());
	}

	record SampleRestaurant(String id, String name, String cuisine, String location) {}
}
