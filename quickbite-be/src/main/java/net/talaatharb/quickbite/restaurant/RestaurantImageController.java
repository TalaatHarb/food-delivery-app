package net.talaatharb.quickbite.restaurant;

import java.util.List;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class RestaurantImageController {
	private final JdbcTemplate jdbc;
	private final ImageStore images;

	RestaurantImageController(JdbcTemplate jdbc, ImageStore images) {
		this.jdbc = jdbc;
		this.images = images;
	}

	@GetMapping("/api/restaurants/{id}/logo")
	ResponseEntity<InputStreamResource> logo(@PathVariable String id) {
		return respond(jdbc.query("SELECT logo_object_key FROM restaurants WHERE id = ?",
				(rs, row) -> rs.getString(1), id));
	}

	@GetMapping("/api/restaurants/{id}/menu/{itemId}/image")
	ResponseEntity<InputStreamResource> menuImage(@PathVariable String id, @PathVariable String itemId) {
		return respond(jdbc.query("SELECT image_object_key FROM menu_items WHERE restaurant_id = ? AND id = ?",
				(rs, row) -> rs.getString(1), id, itemId));
	}

	private ResponseEntity<InputStreamResource> respond(List<String> keys) {
		if (keys.isEmpty() || keys.getFirst() == null || keys.getFirst().isBlank()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found");
		}
		try {
			ImageStore.Image image = images.read(keys.getFirst());
			return ResponseEntity.ok().contentType(image.type()).contentLength(image.length())
					.header("X-Content-Type-Options", "nosniff")
					.header("Content-Security-Policy", "default-src 'none'; sandbox")
					.cacheControl(CacheControl.noStore())
					.body(new InputStreamResource(image.data()));
		}
		catch (ImageStore.ImageNotFound ex) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found");
		}
		catch (ImageStore.InvalidImage ex) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stored image is invalid");
		}
		catch (ImageStore.StorageUnavailable ex) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is unavailable");
		}
	}
}
