package net.talaatharb.quickbite.assistant;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonInclude;

import net.talaatharb.quickbite.order.OrderInformation;
import net.talaatharb.quickbite.order.OrderInformation.DeliveryOption;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.Filter;
import tools.jackson.databind.JsonNode;

@Component
class DeliveryOptionsTool implements AssistantTool {
	private static final int MAX_OPTIONS = 10;

	@JsonInclude(JsonInclude.Include.NON_NULL)
	private record Option(String restaurantId, String restaurant, Boolean demo, boolean acceptingOrders, String coverage,
			List<String> deliversToAreas, List<String> deliversToGovernorates, String deliveryFee, String tax, String estimatedMinutes,
			List<String> paymentMethods) {}

	private final OrderInformation orders;
	private final RestaurantCatalog catalog;

	DeliveryOptionsTool(OrderInformation orders, RestaurantCatalog catalog) {
		this.orders = orders;
		this.catalog = catalog;
	}

	@Override
	public String name() {
		return "delivery_options";
	}

	@Override
	public String description() {
		return "Returns delivery coverage, fee, tax, estimated time and payment methods. Give a restaurant to check it, or only an "
				+ "address to list restaurants that deliver there. Coverage UNKNOWN means you must ask for the missing area or governorate.";
	}

	@Override
	public List<Parameter> parameters() {
		return List.of(Parameter.optional("restaurant", "Restaurant ID or name."),
				Parameter.optional("area", "Delivery neighbourhood, such as Zamalek."),
				Parameter.optional("governorate", "Delivery governorate, such as Cairo."));
	}

	@Override
	public Object run(JsonNode arguments, String userId) {
		String restaurant = AssistantTool.text(arguments, "restaurant");
		String area = AssistantTool.text(arguments, "area");
		String governorate = AssistantTool.text(arguments, "governorate");
		if (!restaurant.isEmpty()) {
			Optional<DeliveryOption> option = orders.deliveryOption(restaurant, governorate, area);
			return Map.of("options", List.of(view(option.orElseGet(() -> byName(restaurant, governorate, area)))));
		}
		if (area.isEmpty() && governorate.isEmpty()) {
			throw new ToolException("Give a restaurant, or the customer's area and governorate. Ask the customer if you do not know them.");
		}
		List<DeliveryOption> found = orders.deliveringTo(governorate, area, MAX_OPTIONS + 1);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("options", found.stream().limit(MAX_OPTIONS).map(DeliveryOptionsTool::view).toList());
		if (found.size() > MAX_OPTIONS) result.put("note", "More restaurants deliver there than are listed.");
		else if (area.isEmpty() || governorate.isEmpty()) {
			result.put("note", "More restaurants may match if you give both the area and the governorate.");
		}
		return result;
	}

	private DeliveryOption byName(String name, String governorate, String area) {
		var matches = catalog.find(new Filter(name, "", "", ""), MAX_OPTIONS);
		if (matches.total() == 0) throw new ToolException("No restaurant matches that name.");
		if (matches.total() > 1) {
			throw new ToolException("Several restaurants match. Use one of these IDs: " + matches.items().stream()
					.map(match -> match.id() + " (" + match.name() + ")").collect(Collectors.joining(", ")));
		}
		return orders.deliveryOption(matches.items().getFirst().id(), governorate, area)
				.orElseThrow(() -> new ToolException("No restaurant matches that name."));
	}

	private static Option view(DeliveryOption option) {
		return new Option(option.restaurantId(), option.restaurantName(), option.sampleData() ? true : null, option.orderingEnabled(),
				option.coverage().name(), option.coveredByGovernorate() ? null : option.servedPlaces(),
				option.coveredByGovernorate() ? option.servedPlaces() : null,
				option.deliveryFeeMinor() == null ? null : Money.text(option.deliveryFeeMinor(), option.currency()),
				BigDecimal.valueOf(option.taxBasisPoints(), 2).stripTrailingZeros().toPlainString() + "%",
				minutes(option.minutesMin(), option.minutesMax()), option.paymentMethods());
	}

	private static String minutes(Integer min, Integer max) {
		if (min == null || max == null) return min == null && max == null ? null : String.valueOf(min == null ? max : min);
		return min.equals(max) ? min.toString() : min + "-" + max;
	}
}
