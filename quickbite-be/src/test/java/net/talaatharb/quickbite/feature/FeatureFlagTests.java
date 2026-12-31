package net.talaatharb.quickbite.feature;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class FeatureFlagTests {
	@Autowired MockMvc mvc;

	private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

	@Test
	void aiAssistantFlagExistsAndIsPublic() throws Exception {
		mvc.perform(get("/api/features")).andExpect(status().isOk())
				.andExpect(jsonPath("$.AI_ASSISTANT").isBoolean());
		mvc.perform(get("/api/features/AI_ASSISTANT")).andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("AI_ASSISTANT"));
		mvc.perform(get("/api/features/MISSING")).andExpect(status().isNotFound());
	}

	@Test
	void adminCreatesAndTogglesFlags() throws Exception {
		mvc.perform(post("/api/admin/features").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"NEW_CHECKOUT\",\"enabled\":false}"))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.enabled").value(false));
		mvc.perform(post("/api/admin/features").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"NEW_CHECKOUT\"}")).andExpect(status().isConflict());
		mvc.perform(post("/api/admin/features").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"bad name\"}")).andExpect(status().isBadRequest());
		mvc.perform(put("/api/admin/features/NEW_CHECKOUT").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"enabled\":true}")).andExpect(status().isOk());
		mvc.perform(get("/api/features/NEW_CHECKOUT")).andExpect(jsonPath("$.enabled").value(true));
		mvc.perform(put("/api/admin/features/NEW_CHECKOUT").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{}")).andExpect(status().isBadRequest());
		mvc.perform(put("/api/admin/features/UNKNOWN").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"enabled\":true}")).andExpect(status().isNotFound());
	}

	@Test
	void adminApisRequireAdminRole() throws Exception {
		mvc.perform(post("/api/admin/features").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
				.andExpect(status().isUnauthorized());
		mvc.perform(put("/api/admin/features/AI_ASSISTANT").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
				.contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}")).andExpect(status().isForbidden());
	}
}
