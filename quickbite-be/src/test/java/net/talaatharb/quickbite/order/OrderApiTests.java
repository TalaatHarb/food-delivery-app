package net.talaatharb.quickbite.order;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class OrderApiTests {
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired CustomerAccountService accounts;

	private static final String REQUEST = """
			{"restaurantId":"alpha","items":[{"menuItemId":"pizza","quantity":2}],
			 "address":{"contactName":"Customer Example","phone":"+201012345678","governorate":"Cairo",
			 "area":"Zamalek","streetAddress":"1 Example Street","building":"10","apartment":"4",
			 "instructions":"Call on arrival"},"paymentMethod":"CASH_ON_DELIVERY","expectedTotalMinor":29860}""";

	/** Orders block deleting restaurants, so none may remain for other test classes sharing the database. */
	@AfterEach
	void removeOrders() {
		jdbc.update("delete from customer_orders");
	}

	@BeforeEach
	void setup() {
		jdbc.update("delete from customer_addresses");
		jdbc.update("delete from customer_profiles");
		jdbc.update("delete from customer_order_items");
		jdbc.update("delete from customer_orders");
		jdbc.update("delete from restaurant_delivery_areas");
		jdbc.update("delete from menu_items");
		jdbc.update("delete from restaurants");
		jdbc.update("""
				insert into restaurants (id, name, cuisine, location, governorate, ordering_enabled)
				values ('alpha', 'Alpha', 'Italian', 'Zamalek', 'Cairo', true)""");
		jdbc.update("""
				insert into menu_items (id, restaurant_id, name, category, price_minor, currency, sample_data)
				values ('pizza', 'alpha', 'Pizza', 'Mains', 12000, 'EGP', false)""");
	}

	@Test
	void quotesServerPricesAndAppliesConfiguredFallbackFeeAndTax() throws Exception {
		mvc.perform(post("/api/orders/quote").with(customer("customer-1")).contentType(MediaType.APPLICATION_JSON)
				.content(REQUEST))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].unitPriceMinor").value(12000))
			.andExpect(jsonPath("$.subtotalMinor").value(24000))
			.andExpect(jsonPath("$.deliveryFeeMinor").value(2500))
			.andExpect(jsonPath("$.taxBasisPoints").value(1400))
			.andExpect(jsonPath("$.taxMinor").value(3360))
			.andExpect(jsonPath("$.totalMinor").value(29860))
			.andExpect(jsonPath("$.sampleData").value(false));
	}

	@Test
	void createsCashOrderAndReplaysSameIdempotencyKeyWithoutDuplicatingIt() throws Exception {
		String first = mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("AWAITING_RESTAURANT"))
			.andExpect(jsonPath("$.paymentMethod").value("CASH_ON_DELIVERY"))
			.andExpect(jsonPath("$.restaurantName").value("Alpha"))
			.andExpect(jsonPath("$.totalMinor").value(29860))
			.andReturn().getResponse().getContentAsString();
		String id = com.jayway.jsonpath.JsonPath.read(first, "$.id");
		jdbc.update("update restaurants set name = 'Renamed' where id = 'alpha'");
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.restaurantName").value("Alpha"));
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST.replace("\"quantity\":2", "\"quantity\":3")))
			.andExpect(status().isConflict());
		org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("select count(*) from customer_orders", Integer.class))
			.isEqualTo(1);
	}

	@Test
	void marksSampleRestaurantOrdersAsDemoAndDoesNotClaimTheyWerePlaced() throws Exception {
		jdbc.update("update restaurants set sample_data = true where id = 'alpha'");
		jdbc.update("update menu_items set sample_data = true where id = 'pizza'");
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "5f35eff2-4c0f-4677-9023-e69b3dc597fe")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.sampleData").value(true))
			.andExpect(jsonPath("$.status").value("DEMO_ONLY"));
	}

	@Test
	void enforcesDeliveryCoverageAvailabilityAndPaymentChoice() throws Exception {
		String outOfArea = REQUEST.replace("\"governorate\":\"Cairo\"", "\"governorate\":\"Giza\"");
		mvc.perform(post("/api/orders/quote").with(customer("customer-1")).contentType(MediaType.APPLICATION_JSON).content(outOfArea))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("Delivery address is outside this restaurant's service area"));
		mvc.perform(post("/api/orders/quote").with(customer("customer-1")).contentType(MediaType.APPLICATION_JSON)
				.content(REQUEST.replace("CASH_ON_DELIVERY", "PAYMOB")))
			.andExpect(status().isBadRequest());
		jdbc.update("update restaurants set ordering_enabled = false where id = 'alpha'");
		mvc.perform(post("/api/orders/quote").with(customer("customer-1")).contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isConflict());
	}

	@Test
	void requiresAndChecksTheReviewedServerQuoteAtPlacement() throws Exception {
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON)
				.content(REQUEST.replace(",\"expectedTotalMinor\":29860", "")))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "5f35eff2-4c0f-4677-9023-e69b3dc597fe")
				.contentType(MediaType.APPLICATION_JSON)
				.content(REQUEST.replace("\"expectedTotalMinor\":29860", "\"expectedTotalMinor\":1")))
			.andExpect(status().isConflict());
	}

	@Test
	void validatesQuantitiesAndPreventsCustomerDataDisclosure() throws Exception {
		String invalidQuantity = REQUEST.replace("\"quantity\":2", "\"quantity\":0");
		mvc.perform(post("/api/orders/quote").with(customer("customer-1")).contentType(MediaType.APPLICATION_JSON).content(invalidQuantity))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isCreated())
			.andReturn().getResponse();
		String id = jdbc.queryForObject("select id from customer_orders", String.class);
		mvc.perform(get("/api/orders/" + id).with(customer("different-customer")))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/orders/" + id).with(customer("customer-1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.address.phone").value("+201012345678"));
	}

	@Test
	void listsOnlyTheCustomersOrdersAndSavedAddresses() throws Exception {
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isCreated());
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "5f35eff2-4c0f-4677-9023-e69b3dc597fe")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST))
			.andExpect(status().isCreated());
		mvc.perform(post("/api/orders").with(customer("customer-2"))
				.header("Idempotency-Key", "662ada96-6ddd-4504-9b57-625b709a3a13")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST.replace("1 Example Street", "Other Street")))
			.andExpect(status().isCreated());
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "bfab4b78-66bf-4a41-ac74-40c09458dc6f")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST.replace("1 Example Street", "Second Street")))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/orders").with(customer("customer-1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(3)))
			.andExpect(jsonPath("$.items[0].status").value("AWAITING_RESTAURANT"));
		mvc.perform(get("/api/orders?page=0&size=2").with(customer("customer-1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.hasNext").value(true));
		mvc.perform(get("/api/orders?page=1&size=2").with(customer("customer-1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.hasNext").value(false));
		mvc.perform(get("/api/orders/addresses").with(customer("customer-1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[*].streetAddress", containsInAnyOrder("1 Example Street", "Second Street")));
		mvc.perform(get("/api/orders/addresses").with(customer("customer-2")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].streetAddress").value("Other Street"));
		mvc.perform(get("/api/orders").with(customer("customer-3")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	void rejectsInvalidOrderHistoryPagination() throws Exception {
		mvc.perform(get("/api/orders?page=-1").with(customer("customer-1")))
			.andExpect(status().isBadRequest());
		mvc.perform(get("/api/orders?size=101").with(customer("customer-1")))
			.andExpect(status().isBadRequest());
	}

	@Test
	void importsHistoricalAddressesOnlyOnceWithoutChangingOrders() throws Exception {
		mvc.perform(post("/api/orders").with(customer("customer-1"))
				.header("Idempotency-Key", "4dcd70a8-fb6d-44f1-8c31-45c9518e2dd4")
				.contentType(MediaType.APPLICATION_JSON).content(REQUEST)).andExpect(status().isCreated());
		jdbc.update("DELETE FROM customer_addresses");
		jdbc.update("DELETE FROM customer_profiles");
		jdbc.update("DELETE FROM quickbite_data_migrations WHERE name = 'order-address-book-v1'");
		accounts.run(null);
		String id = jdbc.queryForObject("SELECT id FROM customer_addresses", String.class);
		mvc.perform(delete("/api/orders/addresses/" + id).with(customer("customer-1")))
				.andExpect(status().isNoContent());
		accounts.run(null);
		mvc.perform(get("/api/orders/addresses").with(customer("customer-1")))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		String orderId = jdbc.queryForObject("SELECT id FROM customer_orders", String.class);
		mvc.perform(get("/api/orders/" + orderId).with(customer("customer-1")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.address.streetAddress").value("1 Example Street"));
	}

	private static org.springframework.test.web.servlet.request.RequestPostProcessor customer(String subject) {
		return jwt().jwt(token -> token.subject(subject))
				.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
	}
}
