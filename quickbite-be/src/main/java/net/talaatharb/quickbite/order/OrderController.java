package net.talaatharb.quickbite.order;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import net.talaatharb.quickbite.order.OrderModels.OrderDetails;
import net.talaatharb.quickbite.order.OrderModels.OrderQuote;
import net.talaatharb.quickbite.order.OrderModels.OrderPage;
import net.talaatharb.quickbite.order.OrderModels.DeliveryAddress;
import net.talaatharb.quickbite.order.OrderModels.PlaceOrderRequest;
import net.talaatharb.quickbite.order.OrderModels.PlaceOrderResult;

@RestController
@RequestMapping("/api/orders")
class OrderController {
	private final OrderService orders;

	OrderController(OrderService orders) {
		this.orders = orders;
	}

	@PostMapping("/quote")
	OrderQuote quote(@RequestBody PlaceOrderRequest request) {
		return orders.quote(request);
	}

	@GetMapping
	OrderPage list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return orders.listOrders(jwt.getSubject(), page, size);
	}

	@GetMapping("/addresses")
	List<DeliveryAddress> addresses(@AuthenticationPrincipal Jwt jwt) {
		return orders.savedAddresses(jwt.getSubject());
	}

	@PostMapping
	ResponseEntity<OrderDetails> place(@AuthenticationPrincipal Jwt jwt,
			@RequestHeader("Idempotency-Key") String key, @RequestBody PlaceOrderRequest request) {
		PlaceOrderResult result = orders.placeOrder(jwt.getSubject(), key, request);
		return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(result.order());
	}

	@GetMapping("/{id}")
	OrderDetails get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		try {
			UUID.fromString(id);
		}
		catch (IllegalArgumentException exception) {
			throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
		}
		return orders.getOrder(jwt.getSubject(), id);
	}
}
