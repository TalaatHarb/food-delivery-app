package net.talaatharb.quickbite.order;

import org.springframework.web.bind.annotation.*;

import net.talaatharb.quickbite.order.DeliveryModels.*;

@RestController
@RequestMapping("/api/admin/orders")
class AdminOrderController {
	private final DeliveryService deliveries;

	AdminOrderController(DeliveryService deliveries) {
		this.deliveries = deliveries;
	}

	@GetMapping
	AdminOrderPage list(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return deliveries.listOrders(page, size);
	}

	@GetMapping("/statistics")
	OrderStatistics statistics() {
		return deliveries.statistics();
	}

	@GetMapping("/{id}/tracking")
	Tracking tracking(@PathVariable String id) {
		return deliveries.adminTracking(id);
	}

	@PutMapping("/{id}/status")
	Tracking status(@PathVariable String id, @RequestBody StatusUpdate request) {
		return deliveries.updateStatus(id, request);
	}

	@PutMapping("/{id}/driver")
	Tracking driver(@PathVariable String id, @RequestBody DriverUpdate request) {
		return deliveries.updateDriver(id, request);
	}

	@PutMapping("/{id}/location")
	Tracking location(@PathVariable String id, @RequestBody LocationUpdate request) {
		return deliveries.updateLocation(id, request);
	}
}
