package net.talaatharb.quickbite.assistant;

import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;

import net.talaatharb.quickbite.assistant.ToolModels.ToolCall;
import net.talaatharb.quickbite.assistant.ToolModels.ToolOutput;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class AssistantToolTests {
	@Autowired AssistantTools tools;
	@Autowired JdbcTemplate jdbc;
	@Autowired ObjectMapper json;

	@BeforeEach
	void data() {
		clean();
		restaurant("alpha", "Alpha Pizza", "Italian", "Zamalek", null, false, true);
		restaurant("beta", "Beta Grill", "Grills", "Maadi", "Cairo", false, true);
		restaurant("gamma", "Gamma Grill", "Grills", "Dokki", "Giza", true, true);
		restaurant("closed", "Closed Kitchen", "Italian", "Zamalek", null, false, false);
		jdbc.update("update restaurants set opening_hours = '10:00-23:00', delivery_minutes_min = 20, delivery_minutes_max = 35 where id = 'alpha'");
		jdbc.update("insert into restaurant_delivery_areas (restaurant_id, area) values ('gamma', 'Dokki'), ('gamma', 'Mohandiseen')");
		jdbc.update("update restaurants set delivery_fee_minor = 1000 where id = 'gamma'");
		dish("margherita", "alpha", "Margherita Pizza", 12050);
		dish("salad", "alpha", "Green Salad", 4000);
		dish("kofta", "beta", "Kofta", 9000);
		dish("kebab", "gamma", "Kebab", 15000);
		order("order-mine", "me", "alpha", false, "PREPARING", null, "2026-01-02T10:00:00Z");
		order("order-demo", "me", "gamma", true, "DEMO_ONLY", "OUT_FOR_DELIVERY", "2026-01-01T10:00:00Z");
		order("order-other", "someone", "beta", false, "DELIVERED", null, "2026-01-03T10:00:00Z");
	}

	@AfterEach
	void clean() {
		for (String table : new String[] {"customer_order_items", "customer_orders", "restaurant_delivery_areas", "menu_items",
				"restaurants"}) {
			jdbc.update("delete from " + table);
		}
	}

	private void restaurant(String id, String name, String cuisine, String location, String governorate, boolean sample,
			boolean open) {
		jdbc.update("""
				insert into restaurants (id, name, cuisine, location, governorate, sample_data, ordering_enabled)
				values (?, ?, ?, ?, ?, ?, ?)""", id, name, cuisine, location, governorate, sample, open);
	}

	private void dish(String id, String restaurant, String name, int price) {
		jdbc.update("""
				insert into menu_items (id, restaurant_id, name, category, price_minor, currency)
				values (?, ?, ?, 'Mains', ?, 'EGP')""", id, restaurant, name, price);
	}

	private void order(String id, String user, String restaurant, boolean sample, String status, String demoStatus, String placed) {
		jdbc.update("""
				insert into customer_orders (id, customer_sub, idempotency_key, request_hash, restaurant_id, restaurant_name,
				    sample_data, status, demo_delivery_status, payment_method, currency, contact_name, phone, governorate,
				    delivery_area, street_address, building, subtotal_minor, delivery_fee_minor, tax_basis_points, tax_minor,
				    total_minor, created_at)
				values (?, ?, ?, 'hash', ?, ?, ?, ?, ?, 'CASH_ON_DELIVERY', 'EGP', 'Private Name', '+201000000000', 'Cairo',
				    'Zamalek', 'Private Street', '1', 24100, 2500, 1400, 3374, 29974, ?)""",
				id, user, id, restaurant, "Restaurant " + restaurant, sample, status, demoStatus,
				java.time.OffsetDateTime.parse(placed));
		jdbc.update("""
				insert into customer_order_items (order_id, menu_item_id, name, quantity, unit_price_minor, line_total_minor)
				values (?, 'margherita', 'Margherita Pizza', 2, 12050, 24100)""", id);
	}

	private ToolOutput run(String userId, String tool, String... arguments) {
		ObjectNode values = json.createObjectNode();
		for (int index = 0; index < arguments.length; index += 2) values.put(arguments[index], arguments[index + 1]);
		return tools.open(json.createObjectNode(), userId).run(new ToolCall("call-1", tool, values));
	}

	private JsonNode result(String userId, String tool, String... arguments) {
		ToolOutput output = run(userId, tool, arguments);
		assertThat(output.success()).as(output.content()).isTrue();
		return json.readTree(output.content());
	}

	@ParameterizedTest
	@CsvSource({"2+3*4,14", "(2+3)*4,20", "0.1+0.2,0.3", "-5+2,-3", "2*-3,-6", "10%4,2", "120.50*2+25,266", "1/3*3,1",
			"100/8,12.5", "1/4,0.25"})
	void calculatesExactDecimals(String expression, String expected) {
		assertThat(result(null, "calculate", "expression", expression).path("result").asString()).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "1/0", "5%0", "1a2", "2+", "(1+2", "1 2", "1..2", "1,000+1", "2**3"})
	void rejectsInvalidExpressions(String expression) {
		assertThat(run(null, "calculate", "expression", expression).success()).isFalse();
	}

	@Test
	void rejectsExpressionsThatWouldExhaustTheServer() {
		for (String expression : new String[] {"(".repeat(400) + "1" + ")".repeat(400), "-".repeat(500) + "1", "1+".repeat(5000) + "1"}) {
			assertThat(run(null, "calculate", "expression", expression).success()).isFalse();
		}
	}

	@Test
	void tellsTheTimeInTheRequestedZone() {
		JsonNode local = result(null, "current_time");
		assertThat(local.path("timeZone").asString()).isEqualTo("Africa/Cairo");
		assertThat(ZonedDateTime.parse(local.path("dateTime").asString())).isCloseTo(ZonedDateTime.now(), within(1, ChronoUnit.MINUTES));
		assertThat(local.path("dayOfWeek").asString()).isNotBlank();
		assertThat(result(null, "current_time", "timeZone", "Asia/Tokyo").path("dateTime").asString()).contains("+09:00");
		assertThat(run(null, "current_time", "timeZone", "Mars/Base").success()).isFalse();
	}

	@Test
	void listsOnlyTheSignedInUsersOrdersWithoutContactDetails() {
		ToolOutput output = run("me", "my_orders");
		JsonNode orders = json.readTree(output.content()).path("orders");
		assertThat(orders.size()).isEqualTo(2);
		assertThat(orders.path(0).path("orderId").asString()).isEqualTo("order-mine");
		assertThat(orders.path(0).path("deliveryStatus").asString()).isEqualTo("PREPARING");
		assertThat(orders.path(0).path("total").asString()).isEqualTo("299.74 EGP");
		assertThat(orders.path(0).path("items").path(0).path("name").asString()).isEqualTo("Margherita Pizza");
		assertThat(orders.path(0).path("items").path(0).path("unitPrice").asString()).isEqualTo("120.50 EGP");
		assertThat(orders.path(0).path("items").path(0).path("lineTotal").asString()).isEqualTo("241.00 EGP");
		assertThat(orders.path(1).path("demo").asBoolean()).isTrue();
		assertThat(orders.path(1).path("deliveryStatus").asString()).isEqualTo("OUT_FOR_DELIVERY");
		assertThat(output.content()).doesNotContain("Private").doesNotContain("+2010").doesNotContain("order-other");
		assertThat(result("me", "my_orders", "limit", "1").path("orders").size()).isEqualTo(1);
		assertThat(result("me", "my_orders", "orderId", "order-demo").path("orders").size()).isEqualTo(1);
	}

	@Test
	void anotherUsersOrderLooksMissingEvenIfTheModelNamesTheUser() {
		ToolOutput other = run("me", "my_orders", "orderId", "order-other", "userId", "someone", "customerSub", "someone");
		assertThat(other.success()).isFalse();
		assertThat(other.content()).isEqualTo(run("me", "my_orders", "orderId", "missing").content());
	}

	@Test
	void guestsAreAskedToSignInForOrders() {
		assertThat(result(null, "my_orders", "orderId", "order-mine").path("signedIn").asBoolean(true)).isFalse();
		assertThat(run(null, "my_orders").content()).contains("sign in").doesNotContain("order-mine");
	}

	@Test
	void findsRestaurantsAndShowsTheMenuOfASingleMatch() {
		JsonNode grills = result(null, "restaurant_info", "cuisine", "grill");
		assertThat(grills.path("totalMatches").asInt()).isEqualTo(2);
		assertThat(grills.path("restaurants").path(1).path("demo").asBoolean()).isTrue();

		JsonNode alpha = result(null, "restaurant_info", "name", "alpha").path("restaurants").path(0);
		assertThat(alpha.path("restaurantId").asString()).isEqualTo("alpha");
		assertThat(alpha.path("openingHours").asString()).isEqualTo("10:00-23:00");
		assertThat(alpha.path("menu").path(1).path("price").asString()).isEqualTo("120.50 EGP");
		assertThat(result(null, "restaurant_info", "restaurantId", "alpha").path("restaurants").path(0)).isEqualTo(alpha);

		assertThat(result(null, "restaurant_info", "cuisine", "pizza").path("restaurants").path(0).path("restaurantId").asString())
				.as("a cuisine that is only on the menu").isEqualTo("alpha");
		JsonNode pizza = result(null, "restaurant_info", "dish", "pizza", "location", "zamalek");
		assertThat(pizza.path("restaurants").path(0).path("menu").size()).as("only matching dishes").isEqualTo(1);
		assertThat(result(null, "restaurant_info", "name", "100%").path("totalMatches").asInt()).isZero();
		assertThat(run(null, "restaurant_info", "restaurantId", "missing").success()).isFalse();
	}

	@Test
	void explainsDeliveryForOneRestaurant() {
		JsonNode alpha = option("restaurant", "alpha", "area", "zamalek");
		assertThat(alpha.path("coverage").asString()).isEqualTo("COVERED");
		assertThat(alpha.path("deliveryFee").asString()).isEqualTo("25.00 EGP");
		assertThat(alpha.path("estimatedMinutes").asString()).isEqualTo("20-35");
		assertThat(alpha.path("paymentMethods").path(0).asString()).isEqualTo("CASH_ON_DELIVERY");
		assertThat(option("restaurant", "alpha", "area", "Maadi").path("coverage").asString()).isEqualTo("NOT_COVERED");
		assertThat(option("restaurant", "alpha").path("coverage").asString()).isEqualTo("UNKNOWN");
		assertThat(option("restaurant", "beta", "area", "Maadi").path("coverage").asString()).as("needs a governorate").isEqualTo("UNKNOWN");
		assertThat(option("restaurant", "beta", "governorate", "Cairo").path("coverage").asString()).isEqualTo("COVERED");
		JsonNode gamma = option("restaurant", "gamma", "area", "Mohandiseen", "governorate", "Giza");
		assertThat(gamma.path("coverage").asString()).isEqualTo("COVERED");
		assertThat(gamma.path("deliveryFee").asString()).isEqualTo("10.00 EGP");
		assertThat(gamma.path("demo").asBoolean()).isTrue();
		assertThat(option("restaurant", "Closed").path("acceptingOrders").asBoolean(true)).isFalse();
		assertThat(run(null, "delivery_options", "restaurant", "grill").content()).contains("Beta Grill").contains("Gamma Grill");
	}

	@Test
	void listsRestaurantsDeliveringToAnAddress() {
		assertThat(result(null, "delivery_options", "area", "Zamalek").path("options").findValuesAsString("restaurantId"))
				.containsExactly("alpha");
		assertThat(result(null, "delivery_options", "area", "Dokki", "governorate", "cairo").path("options")
				.findValuesAsString("restaurantId")).containsExactly("beta", "gamma");
		assertThat(run(null, "delivery_options").success()).isFalse();
	}

	@Test
	void proposesACartItemWithoutClaimingItWasAdded() {
		ToolOutput output = run(null, "add_to_cart", "restaurant", "alpha pizza", "item", "margherita", "quantity", "2");
		assertThat(output.success()).as(output.content()).isTrue();
		JsonNode told = json.readTree(output.content());
		assertThat(told.path("status").asString()).isEqualTo("AWAITING_CUSTOMER_CONFIRMATION");
		assertThat(told.path("total").asString()).isEqualTo("241.00 EGP");
		assertThat(output.action().type()).isEqualTo("cart");
		JsonNode proposal = json.valueToTree(output.action().data());
		assertThat(proposal.path("restaurant").path("restaurantId").asString()).isEqualTo("alpha");
		assertThat(proposal.path("restaurant").path("restaurantName").asString()).isEqualTo("Alpha Pizza");
		assertThat(proposal.path("item").path("id").asString()).isEqualTo("margherita");
		assertThat(proposal.path("item").path("priceMinor").asInt()).isEqualTo(12050);
		assertThat(proposal.path("quantity").asInt()).isEqualTo(2);
		ToolOutput byIds = run("me", "add_to_cart", "restaurant", "alpha", "item", "salad");
		assertThat(json.valueToTree(byIds.action().data()).path("quantity").asInt()).isEqualTo(1);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {"alpha|burger|1|Green Salad", "alpha|a|1|Margherita Pizza", "alpha|salad|0|quantity",
			"alpha|salad|100|quantity", "alpha|salad|1.5|quantity", "alpha|salad|many|quantity", "nowhere|salad|1|restaurant",
			"grill|kofta|1|Beta Grill", "closed|salad|1|not accepting"})
	void refusesCartItemsItCannotPropose(String restaurant, String item, String quantity, String explanation) {
		ToolOutput output = run(null, "add_to_cart", "restaurant", restaurant, "item", item, "quantity", quantity);
		assertThat(output.success()).isFalse();
		assertThat(output.content()).contains(explanation);
		assertThat(output.action()).isNull();
	}

	private JsonNode option(String... arguments) {
		return result(null, "delivery_options", arguments).path("options").path(0);
	}
}
