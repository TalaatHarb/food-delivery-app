package net.talaatharb.quickbite.order;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class CustomerAccountTests {
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;

	private static final String ADDRESS = """
			{"contactName":"Example Customer","phone":"01234567890","governorate":"Cairo","area":"Zamalek",
			"streetAddress":"Example Street","building":"1","apartment":"","instructions":""}""";

	@BeforeEach
	void setup() {
		jdbc.update("DELETE FROM customer_addresses");
		jdbc.update("DELETE FROM customer_profiles");
	}

	@Test
	void profileAndAddressesArePrivateAndEditable() throws Exception {
		mvc.perform(put("/api/orders/profile").with(customer("a")).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Example\",\"phone\":\"01234567890\"}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Example"));
		mvc.perform(get("/api/orders/profile").with(customer("b")))
			.andExpect(status().isOk()).andExpect(jsonPath("$.name").doesNotExist());
		String result = mvc.perform(post("/api/orders/addresses").with(customer("a"))
				.contentType(MediaType.APPLICATION_JSON).content(ADDRESS))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String id = com.jayway.jsonpath.JsonPath.read(result, "$.id");
		mvc.perform(put("/api/orders/addresses/" + id).with(customer("b"))
				.contentType(MediaType.APPLICATION_JSON).content(ADDRESS)).andExpect(status().isNotFound());
		mvc.perform(delete("/api/orders/addresses/" + id).with(customer("b"))).andExpect(status().isNotFound());
		mvc.perform(put("/api/orders/addresses/" + id).with(customer("a"))
				.contentType(MediaType.APPLICATION_JSON).content(ADDRESS.replace("Example Street", "New Street")))
			.andExpect(status().isOk()).andExpect(jsonPath("$.streetAddress").value("New Street"));
		mvc.perform(get("/api/orders/addresses").with(customer("b")))
			.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(delete("/api/orders/addresses/" + id).with(customer("a"))).andExpect(status().isNoContent());
		mvc.perform(get("/api/orders/addresses").with(customer("a")))
			.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void rejectsInvalidAddressAndRequiresAuthentication() throws Exception {
		mvc.perform(post("/api/orders/addresses").with(customer("a")).contentType(MediaType.APPLICATION_JSON)
				.content(ADDRESS.replace("01234567890", "bad")))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Enter a valid contact phone number"));
		mvc.perform(get("/api/orders/profile")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/orders/addresses").contentType(MediaType.APPLICATION_JSON).content(ADDRESS))
			.andExpect(status().isUnauthorized());
	}

	private static org.springframework.test.web.servlet.request.RequestPostProcessor customer(String subject) {
		return jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
	}
}
