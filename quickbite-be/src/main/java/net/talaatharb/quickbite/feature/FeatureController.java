package net.talaatharb.quickbite.feature;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.feature.FeatureModels.*;

@RestController
class FeatureController {
	private final FeatureService features;

	FeatureController(FeatureService features) {
		this.features = features;
	}

	@GetMapping("/api/features")
	Map<String, Boolean> all() {
		return features.all();
	}

	@GetMapping("/api/features/{name}")
	Flag get(@PathVariable String name) {
		return features.get(name);
	}

	@PostMapping("/api/admin/features")
	ResponseEntity<Flag> create(@RequestBody CreateFlag request) {
		if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A feature flag is required");
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(features.create(request.name(), Boolean.TRUE.equals(request.enabled())));
	}

	@PutMapping("/api/admin/features/{name}")
	Flag set(@PathVariable String name, @RequestBody SetFlag request) {
		if (request == null || request.enabled() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An enabled value (true or false) is required");
		}
		return features.set(name, request.enabled());
	}
}
