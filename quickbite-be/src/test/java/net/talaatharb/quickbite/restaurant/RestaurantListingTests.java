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
class RestaurantListingTests {
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;

	@BeforeEach
	void setup() {
		jdbc.update("delete from restaurants");
		jdbc.update("insert into restaurants (id, name, cuisine, location) values (?, ?, ?, ?)", "1", "Alpha", "Italian", "Cairo");
		jdbc.update("insert into restaurants (id, name, cuisine, location) values (?, ?, ?, ?)", "2", "Beta", "Egyptian", "Giza");
		jdbc.update("insert into restaurants (id, name, cuisine, location) values (?, ?, ?, ?)", "3", "Gamma", "Italian", "Giza");
	}

	@Test
	void listsPublicResultsInStablePages() throws Exception {
		mvc.perform(get("/api/restaurants").param("page", "1").param("size", "2"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].name").value("Gamma"))
			.andExpect(jsonPath("$.totalPages").value(2))
			.andExpect(jsonPath("$.totalElements").value(3));
	}

	@Test
	void searchesNameCuisineAndLocationWithoutWildcardInterpretation() throws Exception {
		for (String query : new String[] {"alpha", "ITALIAN", " cairo "}) {
			mvc.perform(get("/api/restaurants").param("search", query))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].name").value("Alpha"));
		}
		for (String query : new String[] {"%", "_", "!"}) {
			mvc.perform(get("/api/restaurants").param("search", query))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(0)));
		}
	}

	@Test
	void rejectsInvalidPagination() throws Exception {
		for (String[] params : new String[][] {{"page", "-1"}, {"size", "0"}, {"size", "101"}, {"page", "abc"}, {"search", "x".repeat(201)}}) {
			mvc.perform(get("/api/restaurants").param(params[0], params[1]))
				.andExpect(status().isBadRequest());
		}
	}
}
