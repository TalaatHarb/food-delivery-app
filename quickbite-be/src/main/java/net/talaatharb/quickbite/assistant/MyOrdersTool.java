package net.talaatharb.quickbite.assistant;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonInclude;

import net.talaatharb.quickbite.order.OrderInformation;
import net.talaatharb.quickbite.order.OrderInformation.CustomerOrder;
import tools.jackson.databind.JsonNode;

@Component
class MyOrdersTool implements AssistantTool {
	private static final int DEFAULT_LIMIT = 3;
	private static final int MAX_LIMIT = 10;

	private record Item(String name, int quantity, String unitPrice, String lineTotal) {}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	private record Order(String orderId, String restaurant, String deliveryStatus, String placedAt, String updatedAt, List<Item> items,
			String subtotal, String deliveryFee, String tax, String total, String paymentMethod, Boolean demo) {}

	private final OrderInformation orders;

	MyOrdersTool(OrderInformation orders) {
		this.orders = orders;
	}

	@Override
	public String name() {
		return "my_orders";
	}

	@Override
	public String description() {
		return "Returns the signed-in customer's own orders, newest first, with items, prices and delivery status. "
				+ "Orders marked demo are for illustration and are never delivered.";
	}

	@Override
	public List<Parameter> parameters() {
		return List.of(Parameter.optional("orderId", "Full ID of one order. Leave it out to list recent orders."),
				new Parameter("limit", "integer", "How many recent orders to list, 1 to 10. The default is 3.", false));
	}

	@Override
	public Object run(JsonNode arguments, String userId) {
		if (userId == null) {
			return Map.of("signedIn", false, "message", "The customer is not signed in. Ask them to sign in to see their orders.");
		}
		String orderId = AssistantTool.text(arguments, "orderId");
		if (!orderId.isEmpty()) {
			return orders.order(userId, orderId).map(order -> Map.of("orders", List.of(view(order))))
					.orElseThrow(() -> new ToolException("This customer has no order with that ID. List their orders instead."));
		}
		int limit = Math.clamp(arguments.path("limit").asInt(DEFAULT_LIMIT), 1, MAX_LIMIT);
		return Map.of("orders", orders.recentOrders(userId, limit).stream().map(MyOrdersTool::view).toList());
	}

	private static Order view(CustomerOrder order) {
		String currency = order.currency();
		return new Order(order.id(), order.restaurantName(), order.deliveryStatus() == null ? "NOT_STARTED" : order.deliveryStatus(),
				order.placedAt(), order.updatedAt(),
				order.items().stream().map(item -> new Item(item.name(), item.quantity(),
						Money.text(item.unitPriceMinor(), currency), Money.text(item.lineTotalMinor(), currency))).toList(),
				Money.text(order.subtotalMinor(), currency), Money.text(order.deliveryFeeMinor(), currency),
				Money.text(order.taxMinor(), currency), Money.text(order.totalMinor(), currency), order.paymentMethod(),
				order.sampleData() ? true : null);
	}
}
