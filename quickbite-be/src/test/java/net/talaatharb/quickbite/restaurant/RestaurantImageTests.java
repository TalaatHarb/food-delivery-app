package net.talaatharb.quickbite.restaurant;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class RestaurantImageTests {
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@MockitoBean ImageStore images;

	@BeforeEach
	void setup() {
		jdbc.update("delete from menu_items");
		jdbc.update("delete from restaurants");
		jdbc.update("insert into restaurants (id, name, cuisine, location, logo_object_key) values ('alpha', 'Alpha', 'Italian', 'Cairo', 'logos/a.png')");
		jdbc.update("insert into restaurants (id, name, cuisine, location) values ('beta', 'Beta', 'Italian', 'Cairo')");
		jdbc.update("""
				insert into menu_items (id, restaurant_id, name, category, price_minor, currency, image_object_key)
				values ('pizza', 'alpha', 'Pizza', 'Mains', 12000, 'EGP', 'food/pizza.png')""");
	}

	@Test
	void exposesOnlyReferencedImagesThroughCatalogUrls() throws Exception {
		when(images.read("logos/a.png")).thenReturn(image());
		when(images.read("food/pizza.png")).thenReturn(image());
		mvc.perform(get("/api/restaurants/alpha"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.logoUrl").value("/api/restaurants/alpha/logo"))
			.andExpect(jsonPath("$.menu[0].imageUrl").value("/api/restaurants/alpha/menu/pizza/image"));
		mvc.perform(get("/api/restaurants"))
			.andExpect(jsonPath("$.items[0].logoUrl").value("/api/restaurants/alpha/logo"));
		for (String path : new String[] {"/api/restaurants/alpha/logo", "/api/restaurants/alpha/menu/pizza/image"}) {
			mvc.perform(get(path)).andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_PNG))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(content().bytes("image".getBytes(StandardCharsets.UTF_8)));
		}
		mvc.perform(get("/api/restaurants/beta/menu/pizza/image")).andExpect(status().isNotFound());
		mvc.perform(get("/api/restaurants/beta/logo")).andExpect(status().isNotFound());
		mvc.perform(get("/api/restaurants/missing/logo")).andExpect(status().isNotFound());
		verify(images, times(1)).read("logos/a.png");
		verify(images, times(1)).read("food/pizza.png");
		verifyNoMoreInteractions(images);
	}

	@Test
	void distinguishesMissingObjectsFromStorageFailures() throws Exception {
		when(images.read("logos/a.png")).thenThrow(new ImageStore.ImageNotFound());
		mvc.perform(get("/api/restaurants/alpha/logo")).andExpect(status().isNotFound());
		doThrow(new ImageStore.StorageUnavailable("unavailable")).when(images).read("logos/a.png");
		mvc.perform(get("/api/restaurants/alpha/logo")).andExpect(status().isServiceUnavailable());
	}

	private ImageStore.Image image() {
		byte[] bytes = "image".getBytes(StandardCharsets.UTF_8);
		return new ImageStore.Image(new ByteArrayInputStream(bytes), bytes.length, MediaType.IMAGE_PNG);
	}
}
