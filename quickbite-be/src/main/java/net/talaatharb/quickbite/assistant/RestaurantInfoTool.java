package net.talaatharb.quickbite.assistant;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonInclude;

import net.talaatharb.quickbite.restaurant.RestaurantCatalog;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.Filter;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.MenuItem;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.RestaurantDetails;
import tools.jackson.databind.JsonNode;

@Component
class RestaurantInfoTool implements AssistantTool {
	private static final int MAX_RESTAURANTS = 8;
	private static final int MAX_MENU_ITEMS = 40;
	private static final int MAX_MATCHING_DISHES = 5;

	@JsonInclude(JsonInclude.Include.NON_NULL)
	private record Dish(String name, String category, String description, String price) {}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	private record Restaurant(String restaurantId, String name, String cuisine, String location, Boolean demo, Boolean acceptingOrders,
			String description, String openingHours, List<Dish> menu, Integer menuItemsNotShown) {}

	private final RestaurantCatalog catalog;

	RestaurantInfoTool(RestaurantCatalog catalog) {
		this.catalog = catalog;
	}

	@Override
	public String name() {
		return "restaurant_info";
	}

	@Override
	public String description() {
		return "Finds restaurants and their opening hours, menu and prices. The filters are combined. A single match includes its "
				+ "whole menu. Restaurants marked demo are illustrative and not real.";
	}

	@Override
	public List<Parameter> parameters() {
		return List.of(Parameter.optional("restaurantId", "ID from an earlier result, to get that restaurant's menu."),
				Parameter.optional("name", "Part of the restaurant's name."),
				Parameter.optional("cuisine", "One cuisine in English, such as Italian."),
				Parameter.optional("location", "Neighbourhood or governorate, such as Zamalek."),
				Parameter.optional("dish", "One dish or menu category, such as pizza."));
	}

	@Override
	public Object run(JsonNode arguments, String userId) {
		String dish = AssistantTool.text(arguments, "dish");
		String id = AssistantTool.text(arguments, "restaurantId");
		if (!id.isEmpty()) {
			RestaurantDetails details = catalog.details(id)
					.orElseThrow(() -> new ToolException("There is no restaurant with that ID. Search by name instead."));
			return Map.of("totalMatches", 1, "restaurants", List.of(full(details, dish)));
		}
		var matches = catalog.find(new Filter(AssistantTool.text(arguments, "name"), AssistantTool.text(arguments, "cuisine"),
				AssistantTool.text(arguments, "location"), dish), MAX_RESTAURANTS);
		boolean single = matches.total() == 1;
		List<Restaurant> restaurants = matches.items().stream().map(match -> {
			// Only a single match or a dish search needs the menu.
			Optional<RestaurantDetails> details = single || !dish.isEmpty() ? catalog.details(match.id()) : Optional.empty();
			if (single && details.isPresent()) return full(details.get(), dish);
			return new Restaurant(match.id(), match.name(), match.cuisine(), match.location(), match.sampleData() ? true : null, null,
					null, null, details.map(value -> dishes(value.menu(), dish).stream().limit(MAX_MATCHING_DISHES)
							.map(RestaurantInfoTool::view).toList()).orElse(null), null);
		}).toList();
		return Map.of("totalMatches", matches.total(), "restaurants", restaurants);
	}

	/** The ID of the only restaurant whose name contains the text. */
	static String idByName(RestaurantCatalog catalog, String name) {
		var matches = catalog.find(new Filter(name, "", "", ""), MAX_RESTAURANTS);
		if (matches.total() == 0) throw new ToolException("No restaurant matches that name.");
		if (matches.total() > 1) {
			throw new ToolException("Several restaurants match. Use one of these IDs: " + matches.items().stream()
					.map(match -> match.id() + " (" + match.name() + ")").collect(Collectors.joining(", ")));
		}
		return matches.items().getFirst().id();
	}

	private static Restaurant full(RestaurantDetails details, String dish) {
		List<MenuItem> menu = dishes(details.menu(), dish);
		int hidden = details.menu().size() - Math.min(menu.size(), MAX_MENU_ITEMS);
		return new Restaurant(details.id(), details.name(), details.cuisine(), details.location(), details.sampleData() ? true : null,
				details.orderingEnabled(), details.description(), details.openingHours(),
				menu.stream().limit(MAX_MENU_ITEMS).map(RestaurantInfoTool::view).toList(), hidden == 0 ? null : hidden);
	}

	private static List<MenuItem> dishes(List<MenuItem> menu, String dish) {
		String wanted = dish.toLowerCase(Locale.ROOT);
		return menu.stream().filter(item -> item.name().toLowerCase(Locale.ROOT).contains(wanted)
				|| item.category().toLowerCase(Locale.ROOT).contains(wanted)).toList();
	}

	private static Dish view(MenuItem item) {
		return new Dish(item.name(), item.category(), item.description(), Money.text(item.priceMinor(), item.currency()));
	}
}
