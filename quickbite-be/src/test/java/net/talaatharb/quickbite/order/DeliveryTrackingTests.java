package net.talaatharb.quickbite.order;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class DeliveryTrackingTests {
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;

	/** Orders block deleting restaurants, so none may remain for other test classes sharing the database. */
	@AfterEach
	void removeOrders() {
		jdbc.update("delete from customer_orders");
	}

	@BeforeEach
	void setup() {
		jdbc.update("delete from customer_order_items");
		jdbc.update("delete from customer_orders");
		jdbc.update("delete from restaurant_delivery_areas");
		jdbc.update("delete from menu_items");
		jdbc.update("delete from restaurants");
		jdbc.update("""
				insert into restaurants (id, name, cuisine, location, governorate, ordering_enabled)
				values ('alpha', 'Alpha', 'Italian', 'Zamalek', 'Cairo', true)""");
		jdbc.update("""
				insert into menu_items (id, restaurant_id, name, category, price_minor, currency)
				values ('pizza', 'alpha', 'Pizza', 'Mains', 12000, 'EGP')""");
	}

	@Test
	void adminApisRequireAdminAndTrackingRequiresItsCustomerOwner() throws Exception {
		String id = createOrder(false);
		for (String path : new String[] {"/api/admin/orders", "/api/admin/orders/statistics",
				"/api/admin/orders/" + id + "/tracking"}) {
			mvc.perform(get(path)).andExpect(status().isUnauthorized());
			mvc.perform(get(path).with(customer("owner"))).andExpect(status().isForbidden());
			mvc.perform(get(path).with(admin())).andExpect(status().isOk());
		}
		mvc.perform(put("/api/admin/orders/" + id + "/status").with(customer("owner"))
				.contentType(MediaType.APPLICATION_JSON).content(change("CONFIRMED", 0)))
				.andExpect(status().isForbidden());
		for (String action : new String[] {"driver", "location"}) {
			mvc.perform(put("/api/admin/orders/" + id + "/" + action).with(customer("owner"))
					.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
		}
		mvc.perform(get("/api/orders/" + id + "/tracking")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/orders/" + id + "/tracking").with(customer("someone-else")))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/orders/" + id + "/tracking").with(customer("owner")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AWAITING_RESTAURANT"))
				.andExpect(jsonPath("$.location").isEmpty()).andExpect(jsonPath("$.version").value(0));
	}

	@Test
	void enforcesLifecycleDriverAssignmentAndStaleUpdateProtection() throws Exception {
		String id = createOrder(false);
		transition(id, "DELIVERED", 0, 409);
		transition(id, "CONFIRMED", 0, 200);
		transition(id, "PREPARING", 0, 409);
		transition(id, "PREPARING", 1, 200);
		transition(id, "READY_FOR_PICKUP", 2, 200);
		transition(id, "OUT_FOR_DELIVERY", 3, 409);
		assignDriver(id, 3);
		transition(id, "OUT_FOR_DELIVERY", 4, 200);
		transition(id, "DELIVERED", 5, 200);
		transition(id, "CONFIRMED", 6, 409);
		mvc.perform(get("/api/orders/" + id + "/tracking").with(customer("owner")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"))
				.andExpect(jsonPath("$.nextStatus").isEmpty())
				.andExpect(jsonPath("$.driverName").value("Demo Driver"));
		mvc.perform(get("/api/orders/" + id).with(customer("owner")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"));
	}

	@Test
	void demoSimulationUpdatesCustomersWithoutClaimingRealFulfillment() throws Exception {
		String id = createOrder(true);
		mvc.perform(get("/api/orders/" + id + "/tracking").with(customer("owner")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").isEmpty())
				.andExpect(jsonPath("$.nextStatus").value("AWAITING_RESTAURANT"));
		transition(id, "AWAITING_RESTAURANT", 0, 200);
		assignDriver(id, 1);
		mvc.perform(put("/api/admin/orders/" + id + "/location").with(admin())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"latitude\":30.0444,\"longitude\":31.2357,\"expectedVersion\":2}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(3));
		mvc.perform(get("/api/orders/" + id + "/tracking").with(customer("owner")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.sampleData").value(true))
				.andExpect(jsonPath("$.driverName").value("Demo Driver"))
				.andExpect(jsonPath("$.location.latitude").value(30.0444))
				.andExpect(jsonPath("$.location.longitude").value(31.2357))
				.andExpect(jsonPath("$.location.updatedAt").isString());
		mvc.perform(get("/api/orders/" + id).with(customer("owner")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DEMO_ONLY"));
		mvc.perform(put("/api/admin/orders/" + id + "/location").with(admin())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"latitude\":0,\"longitude\":0,\"expectedVersion\":2}"))
				.andExpect(status().isConflict());
		mvc.perform(put("/api/admin/orders/" + id + "/location").with(admin())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"latitude\":90,\"longitude\":180,\"expectedVersion\":3}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.location.latitude").value(90))
				.andExpect(jsonPath("$.location.longitude").value(180));
	}

	@Test
	void rejectsManualRealLocationsInvalidCoordinatesAndUnassignedOrCompletedDemos() throws Exception {
		String real = createOrder(false);
		String demo = createOrder(true);
		String location = "{\"latitude\":30,\"longitude\":31,\"expectedVersion\":0}";
		mvc.perform(put("/api/admin/orders/" + real + "/location").with(admin())
				.contentType(MediaType.APPLICATION_JSON).content(location)).andExpect(status().isConflict());
		mvc.perform(put("/api/admin/orders/" + demo + "/location").with(admin())
				.contentType(MediaType.APPLICATION_JSON).content(location)).andExpect(status().isConflict());
		transition(demo, "AWAITING_RESTAURANT", 0, 200);
		assignDriver(demo, 1);
		for (String invalid : new String[] {
				"{\"latitude\":91,\"longitude\":31,\"expectedVersion\":2}",
				"{\"latitude\":30,\"longitude\":-181,\"expectedVersion\":2}",
				"{\"longitude\":31,\"expectedVersion\":2}" }) {
			mvc.perform(put("/api/admin/orders/" + demo + "/location").with(admin())
					.contentType(MediaType.APPLICATION_JSON).content(invalid)).andExpect(status().isBadRequest());
		}
		mvc.perform(put("/api/admin/orders/" + demo + "/driver").with(admin())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"driverName\":\" \",\"expectedVersion\":2}")).andExpect(status().isBadRequest());
		transition(demo, "CONFIRMED", 2, 200);
		transition(demo, "PREPARING", 3, 200);
		transition(demo, "READY_FOR_PICKUP", 4, 200);
		transition(demo, "OUT_FOR_DELIVERY", 5, 200);
		transition(demo, "DELIVERED", 6, 200);
		mvc.perform(put("/api/admin/orders/" + demo + "/location").with(admin())
				.contentType(MediaType.APPLICATION_JSON).content(location.replace(":0", ":7")))
				.andExpect(status().isConflict());
	}

	@Test
	void paginatesOrdersAndSeparatesRealAndDemoStatistics() throws Exception {
		createOrder(false);
		createOrder(true);
		mvc.perform(get("/api/admin/orders?size=1").with(admin()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.hasNext").value(true))
				.andExpect(jsonPath("$.items[0].tracking").exists());
		mvc.perform(get("/api/admin/orders?page=1&size=1").with(admin()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.hasNext").value(false));
		mvc.perform(get("/api/admin/orders/statistics").with(admin()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.realTotal").value(1))
				.andExpect(jsonPath("$.demoTotal").value(1))
				.andExpect(jsonPath("$.real[0].status").value("AWAITING_RESTAURANT"))
				.andExpect(jsonPath("$.real[0].count").value(1))
				.andExpect(jsonPath("$.demo[0].status").value("NOT_STARTED"))
				.andExpect(jsonPath("$.demo[0].count").value(1));
		mvc.perform(get("/api/admin/orders?page=-1").with(admin())).andExpect(status().isBadRequest());
		mvc.perform(get("/api/admin/orders?size=101").with(admin())).andExpect(status().isBadRequest());
	}

	private String createOrder(boolean demo) throws Exception {
		jdbc.update("update restaurants set sample_data = ? where id = 'alpha'", demo);
		jdbc.update("update menu_items set sample_data = ? where id = 'pizza'", demo);
		String body = mvc.perform(post("/api/orders").with(customer("owner"))
				.header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"restaurantId":"alpha","items":[{"menuItemId":"pizza","quantity":1}],
						 "address":{"contactName":"Customer Example","phone":"+201012345678","governorate":"Cairo",
						 "area":"Zamalek","streetAddress":"Example Street","building":"10"},
						 "paymentMethod":"CASH_ON_DELIVERY","expectedTotalMinor":16180}"""))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return com.jayway.jsonpath.JsonPath.read(body, "$.id");
	}

	private void transition(String id, String state, int version, int expectedStatus) throws Exception {
		mvc.perform(put("/api/admin/orders/" + id + "/status").with(admin())
				.contentType(MediaType.APPLICATION_JSON).content(change(state, version)))
				.andExpect(status().is(expectedStatus));
	}

	private void assignDriver(String id, int version) throws Exception {
		mvc.perform(put("/api/admin/orders/" + id + "/driver").with(admin())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"driverName\":\"Demo Driver\",\"expectedVersion\":" + version + "}"))
				.andExpect(status().isOk());
	}

	private static String change(String state, int version) {
		return "{\"status\":\"" + state + "\",\"expectedVersion\":" + version + "}";
	}

	private static RequestPostProcessor admin() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

	private static RequestPostProcessor customer(String subject) {
		return jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
	}
}
