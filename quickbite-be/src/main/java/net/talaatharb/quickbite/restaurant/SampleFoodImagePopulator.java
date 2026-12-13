package net.talaatharb.quickbite.restaurant;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@Order(20)
@ConditionalOnProperty(name = "quickbite.populate-test-data", havingValue = "true", matchIfMissing = true)
class SampleFoodImagePopulator implements CommandLineRunner {
	private static final Logger log = LoggerFactory.getLogger(SampleFoodImagePopulator.class);
	private final ObjectProvider<S3Client> writers;
	private final JdbcTemplate jdbc;
	private final JsonMapper json;
	private final String bucket;

	SampleFoodImagePopulator(@Qualifier("sampleImageS3Client") ObjectProvider<S3Client> writers,
			JdbcTemplate jdbc, JsonMapper json, @Value("${quickbite.storage.bucket:quickbite-images}") String bucket) {
		this.writers = writers;
		this.jdbc = jdbc;
		this.json = json;
		this.bucket = bucket;
	}

	@Override
	@Transactional
	public void run(String... args) throws IOException {
		S3Client writer = writers.getIfAvailable();
		if (writer == null) throw new IllegalStateException("S3 must be configured with sample image writer credentials when populate test data is enabled");
		List<SampleImage> images;
		try (InputStream input = new ClassPathResource("data/sample-food-images.json").getInputStream();
				InputStream logoInput = new ClassPathResource("data/sample-restaurant-logos.json").getInputStream()) {
			images = new ArrayList<>(json.readValue(input, new TypeReference<List<SampleImage>>() {}));
			List<SampleImage> logos = json.readValue(logoInput, new TypeReference<List<SampleImage>>() {});
			if (images.isEmpty() || logos.isEmpty()) throw new IllegalStateException("Sample image manifest is empty");
			images.addAll(logos);
		}
		var assets = new ArrayList<byte[]>();
		var keys = new HashSet<String>();
		var targetIds = new HashSet<String>();
		for (SampleImage image : images) {
			boolean logo = image.restaurantIds() != null;
			List<String> targets = logo ? image.restaurantIds() : image.menuItemIds();
			String resourcePattern = logo ? "images/logos/[a-z0-9-]+\\.png" : "images/[a-z0-9-]+\\.png";
			String prefix = logo ? "sample-logos/" : "sample-food/";
			if (image.resource() == null || !image.resource().matches(resourcePattern)
					|| image.objectKey() == null || !image.objectKey().matches(prefix + "[a-z0-9-]+\\.png")
					|| !"image/png".equals(image.contentType()) || !keys.add(image.objectKey())
					|| targets == null || targets.isEmpty()
					|| (logo && (targets.size() != 1 || image.menuItemIds() != null
							|| image.initials() == null || !image.initials().matches("[A-Z0-9]{1,2}")
							|| image.cuisine() == null || image.cuisine().isBlank()))
					|| targets.stream().anyMatch(id -> id == null || id.isBlank() || !targetIds.add(prefix + id))) {
				throw new IllegalStateException("Invalid sample image manifest");
			}
			byte[] bytes;
			try (InputStream input = new ClassPathResource(image.resource()).getInputStream()) {
				bytes = input.readAllBytes();
			}
			if (bytes.length > 10 * 1024 * 1024 || bytes.length < 8
					|| !HexFormat.of().formatHex(bytes, 0, 8).equals("89504e470d0a1a0a")
					|| !sha256(bytes).equals(image.sha256())) {
				throw new IllegalStateException("Invalid sample image resource: " + image.resource());
			}
			assets.add(bytes);
		}
		for (int index = 0; index < images.size(); index++) {
			SampleImage image = images.get(index);
			writer.putObject(PutObjectRequest.builder().bucket(bucket).key(image.objectKey())
					.contentType(image.contentType()).build(), RequestBody.fromBytes(assets.get(index)));
		}
		int linked = 0;
		int linkedLogos = 0;
		for (SampleImage image : images) {
			if (image.restaurantIds() != null) {
				linkedLogos += jdbc.update("""
						UPDATE restaurants SET logo_object_key = ? WHERE id = ? AND sample_data = true
						AND (logo_object_key IS NULL OR logo_object_key = '' OR logo_object_key = ?)""",
						image.objectKey(), image.restaurantIds().getFirst(), image.objectKey());
			}
			else {
				for (String id : image.menuItemIds()) {
					linked += jdbc.update("""
							UPDATE menu_items SET image_object_key = ? WHERE id = ? AND sample_data = true
							AND (image_object_key IS NULL OR image_object_key = '' OR image_object_key = ?)""",
							image.objectKey(), id, image.objectKey());
				}
			}
		}
		log.info("Uploaded {} illustrative sample images and linked {} menu items and {} restaurant logos",
				images.size(), linked, linkedLogos);
	}

	private static String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is unavailable", ex);
		}
	}

	record SampleImage(String name, String resource, String objectKey, String contentType, String sha256,
			String model, int seed, String prompt, List<String> menuItemIds, List<String> restaurantIds,
			String cuisine, String initials, String letteringFont) {}
}
