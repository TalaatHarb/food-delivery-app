package net.talaatharb.quickbite.restaurant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class RestaurantDetailsTests {
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;

	@BeforeEach
	void setup() {
		jdbc.update("delete from menu_items");
		jdbc.update("delete from restaurants");
		jdbc.update("""
				insert into restaurants (id, name, cuisine, location, opening_hours, delivery_minutes_min, delivery_minutes_max, sample_data)
				values ('alpha', 'Alpha', 'Italian', 'Cairo', 'Daily 10:00–22:00 (Africa/Cairo)', 30, 45, true)""");
		jdbc.update("""
				insert into menu_items (id, restaurant_id, name, category, description, price_minor, currency)
				values ('pizza', 'alpha', 'Pizza', 'Mains', 'Tomato pizza', 12000, 'EGP')""");
	}

	@Test
	void returnsPublicDetailsAndMenu() throws Exception {
		mvc.perform(get("/api/restaurants/alpha"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Alpha"))
			.andExpect(jsonPath("$.logoUrl").doesNotExist())
			.andExpect(jsonPath("$.openingHours").value("Daily 10:00–22:00 (Africa/Cairo)"))
			.andExpect(jsonPath("$.deliveryMinutesMin").value(30))
			.andExpect(jsonPath("$.sampleData").value(true))
			.andExpect(jsonPath("$.menu", hasSize(1)))
			.andExpect(jsonPath("$.menu[0].name").value("Pizza"))
			.andExpect(jsonPath("$.menu[0].priceMinor").value(12000))
			.andExpect(jsonPath("$.menu[0].currency").value("EGP"))
			.andExpect(jsonPath("$.menu[0].imageUrl").doesNotExist());
		mvc.perform(get("/api/restaurants"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].sampleData").value(true))
			.andExpect(jsonPath("$.items[0].logoUrl").doesNotExist());
	}

	@Test
	void handlesMissingRestaurantsAndEmptyMenus() throws Exception {
		mvc.perform(get("/api/restaurants/missing")).andExpect(status().isNotFound());
		jdbc.update("delete from menu_items");
		mvc.perform(get("/api/restaurants/alpha"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.menu", hasSize(0)));
	}
}
