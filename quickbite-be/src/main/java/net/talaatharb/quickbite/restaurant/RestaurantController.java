package net.talaatharb.quickbite.restaurant;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.restaurant.RestaurantCatalog.Restaurant;
import net.talaatharb.quickbite.restaurant.RestaurantCatalog.RestaurantDetails;

@RestController
@RequestMapping("/api/restaurants")
class RestaurantController {
	private final RestaurantCatalog catalog;

	RestaurantController(RestaurantCatalog catalog) {
		this.catalog = catalog;
	}

	@GetMapping
	RestaurantPage list(@RequestParam(defaultValue = "") String search,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "9") int size) {
		if (page < 0 || size < 1 || size > 100 || search.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid search or pagination parameters");
		}
		var matches = catalog.search(search, size, (long) page * size);
		return new RestaurantPage(matches.items(), page, (matches.total() + size - 1) / size, matches.total());
	}

	@GetMapping("/{id}")
	RestaurantDetails details(@PathVariable String id) {
		return catalog.details(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurant not found"));
	}

	record RestaurantPage(List<Restaurant> items, int page, long totalPages, long totalElements) {}
}
