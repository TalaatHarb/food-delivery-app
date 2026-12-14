package net.talaatharb.quickbite.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class OrderSecurityTests {
	@Autowired MockMvc mvc;

	@Test
	void restaurantDiscoveryRemainsPublic() throws Exception {
		mvc.perform(get("/api/restaurants"))
			.andExpect(status().isOk());
	}

	@Test
	void checkoutRequiresAuthentication() throws Exception {
		mvc.perform(post("/api/orders/quote"))
			.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/orders/addresses")).andExpect(status().isUnauthorized());
	}

	@Test
	void checkoutRequiresCustomerRealmRole() throws Exception {
		mvc.perform(post("/api/orders/quote")
				.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RESTAURANT_STAFF"))))
			.andExpect(status().isForbidden());
		mvc.perform(get("/api/orders/addresses")
				.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RESTAURANT_STAFF"))))
			.andExpect(status().isForbidden());
	}

	@Test
	void customerCanReachTheirOrderEndpoint() throws Exception {
		mvc.perform(get("/api/orders/not-found")
				.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
			.andExpect(status().isNotFound());
	}
}
