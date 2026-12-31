package net.talaatharb.quickbite.assistant;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import net.talaatharb.quickbite.restaurant.RestaurantCatalog;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.MenuItem;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.RestaurantDetails;
import tools.jackson.databind.JsonNode;

/** The cart lives in the customer's browser, so this only proposes an item for the customer to add. */
@Component
class AddToCartTool implements AssistantTool {
	private static final int MAX_QUANTITY = 99;
	private static final int MAX_SUGGESTIONS = 10;

	private record CartRestaurant(String restaurantId, String restaurantName, boolean sampleData) {}
	private record CartProposal(CartRestaurant restaurant, MenuItem item, int quantity) {}
	private record Told(String status, String restaurant, String item, int quantity, String total, String nextStep) {}

	private final RestaurantCatalog catalog;

	AddToCartTool(RestaurantCatalog catalog) {
		this.catalog = catalog;
	}

	@Override
	public String name() {
		return "add_to_cart";
	}

	@Override
	public String description() {
		return "Offers the customer a button that adds a dish to their cart. Call it when they ask to add or order a dish. "
				+ "It does not add anything by itself and does not place an order.";
	}

	@Override
	public List<Parameter> parameters() {
		return List.of(new Parameter("restaurant", "string", "Restaurant ID or name.", true),
				new Parameter("item", "string", "Dish name as written on that restaurant's menu.", true),
				new Parameter("quantity", "integer", "Number of portions, 1 to 99. The default is 1.", false));
	}

	@Override
	public Object run(JsonNode arguments, String userId) {
		String restaurant = AssistantTool.text(arguments, "restaurant");
		String wanted = AssistantTool.text(arguments, "item");
		if (restaurant.isEmpty() || wanted.isEmpty()) throw new ToolException("Both restaurant and item are required.");
		int quantity = quantity(AssistantTool.text(arguments, "quantity"));
		RestaurantDetails details = catalog.details(restaurant)
				.or(() -> catalog.details(RestaurantInfoTool.idByName(catalog, restaurant)))
				.orElseThrow(() -> new ToolException("No restaurant matches that name."));
		if (!details.orderingEnabled()) throw new ToolException("This restaurant is not accepting orders.");
		MenuItem item = find(details.menu(), wanted);
		String total = Money.text((long) item.priceMinor() * quantity, item.currency());
		Told told = new Told("AWAITING_CUSTOMER_CONFIRMATION", details.name(), item.name(), quantity, total,
				"Nothing is in the cart yet. Ask the customer to press the 'Add to cart' button shown in this chat.");
		return new Proposal(told, new ClientAction("cart", new CartProposal(
				new CartRestaurant(details.id(), details.name(), details.sampleData()), item, quantity)));
	}

	private static int quantity(String value) {
		if (value.isEmpty()) return 1;
		try {
			int quantity = new BigDecimal(value).intValueExact();
			if (quantity >= 1 && quantity <= MAX_QUANTITY) return quantity;
		} catch (ArithmeticException | NumberFormatException exception) {
			// Reported below.
		}
		throw new ToolException("quantity must be a whole number from 1 to " + MAX_QUANTITY + ".");
	}

	/** An exact ID or name wins; otherwise the text has to match exactly one dish. */
	private static MenuItem find(List<MenuItem> menu, String wanted) {
		List<MenuItem> matches = menu.stream()
				.filter(item -> item.id().equals(wanted) || item.name().equalsIgnoreCase(wanted)).toList();
		if (matches.isEmpty()) {
			String part = wanted.toLowerCase(java.util.Locale.ROOT);
			matches = menu.stream().filter(item -> item.name().toLowerCase(java.util.Locale.ROOT).contains(part)).toList();
		}
		if (matches.size() == 1) return matches.getFirst();
		String names = (matches.isEmpty() ? menu : matches).stream().limit(MAX_SUGGESTIONS).map(MenuItem::name)
				.collect(Collectors.joining(", "));
		throw new ToolException((matches.isEmpty() ? "That dish is not on the menu. Dishes include: "
				: "Several dishes match. Ask the customer which one: ") + names);
	}
}
