package net.talaatharb.quickbite.order;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import net.talaatharb.quickbite.order.DeliveryModels.Tracking;

@RestController
@RequestMapping("/api/orders")
class DeliveryTrackingController {
	private final DeliveryService deliveries;

	DeliveryTrackingController(DeliveryService deliveries) {
		this.deliveries = deliveries;
	}

	@GetMapping("/{id}/tracking")
	Tracking tracking(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return deliveries.customerTracking(jwt.getSubject(), id);
	}
}
