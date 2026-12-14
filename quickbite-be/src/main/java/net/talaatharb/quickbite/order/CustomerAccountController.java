package net.talaatharb.quickbite.order;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import net.talaatharb.quickbite.order.OrderModels.CustomerProfile;
import net.talaatharb.quickbite.order.OrderModels.DeliveryAddress;
import net.talaatharb.quickbite.order.OrderModels.SavedAddress;

@RestController
@RequestMapping("/api/orders")
class CustomerAccountController {
	private final CustomerAccountService accounts;

	CustomerAccountController(CustomerAccountService accounts) { this.accounts = accounts; }

	@GetMapping("/profile")
	CustomerProfile profile(@AuthenticationPrincipal Jwt jwt) { return accounts.profile(jwt.getSubject()); }

	@PutMapping("/profile")
	CustomerProfile profile(@AuthenticationPrincipal Jwt jwt, @RequestBody CustomerProfile profile) {
		return accounts.updateProfile(jwt.getSubject(), profile);
	}

	@GetMapping("/addresses")
	List<SavedAddress> addresses(@AuthenticationPrincipal Jwt jwt) { return accounts.addresses(jwt.getSubject()); }

	@PostMapping("/addresses")
	@ResponseStatus(HttpStatus.CREATED)
	SavedAddress create(@AuthenticationPrincipal Jwt jwt, @RequestBody DeliveryAddress address) {
		return accounts.create(jwt.getSubject(), address);
	}

	@PutMapping("/addresses/{id}")
	SavedAddress update(@AuthenticationPrincipal Jwt jwt, @PathVariable String id, @RequestBody DeliveryAddress address) {
		return accounts.update(jwt.getSubject(), id, address);
	}

	@DeleteMapping("/addresses/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) { accounts.delete(jwt.getSubject(), id); }
}
