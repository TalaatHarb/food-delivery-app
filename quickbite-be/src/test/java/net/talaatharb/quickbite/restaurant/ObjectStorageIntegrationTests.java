package net.talaatharb.quickbite.restaurant;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.core.io.ClassPathResource;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "QUICKBITE_S3_INTEGRATION_TEST", matches = "true")
@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class ObjectStorageIntegrationTests {
	@Autowired JdbcTemplate jdbc;
	@Autowired MockMvc mvc;
	@Autowired JsonMapper json;
	@Autowired S3Client reader;

	@DynamicPropertySource
	static void storageProperties(DynamicPropertyRegistry registry) {
		registry.add("quickbite.storage.endpoint", () -> System.getenv("QUICKBITE_TEST_S3_ENDPOINT"));
		registry.add("quickbite.storage.access-key", () -> System.getenv("QUICKBITE_TEST_S3_READER_KEY"));
		registry.add("quickbite.storage.secret-key", () -> System.getenv("QUICKBITE_TEST_S3_READER_SECRET"));
	}

	@Test
	@Transactional
	void seedsRealSampleImagesAndServesThemWithReadOnlyCredentials() throws Exception {
		try (S3Client writer = S3Client.builder()
				.endpointOverride(URI.create(System.getenv("QUICKBITE_TEST_S3_ENDPOINT")))
				.region(Region.US_EAST_1).forcePathStyle(true)
				.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(
						System.getenv("QUICKBITE_TEST_S3_SAMPLE_KEY"), System.getenv("QUICKBITE_TEST_S3_SAMPLE_SECRET"))))
				.build()) {
			var beans = new StaticListableBeanFactory();
			beans.addBean("writer", writer);
			new SampleRestaurantPopulator(jdbc, json).run();
			new SampleFoodImagePopulator(beans.getBeanProvider(S3Client.class), jdbc, json, "quickbite-images").run();
			assertThat(jdbc.queryForObject("""
					select count(*) from menu_items where sample_data = true and image_object_key like 'sample-food/%'""",
					Long.class)).isEqualTo(87);
			assertThat(jdbc.queryForObject("""
					select count(*) from restaurants where sample_data = true and logo_object_key like 'sample-logos/%'""",
					Long.class)).isEqualTo(28);
			try (var input = new ClassPathResource("images/logos/potasta-roushdy.png").getInputStream()) {
				mvc.perform(get("/api/restaurants/potasta-roushdy/logo"))
					.andExpect(status().isOk())
					.andExpect(content().contentType("image/png"))
					.andExpect(content().bytes(input.readAllBytes()));
			}
			try (var input = new ClassPathResource("images/baked-potato.png").getInputStream()) {
				mvc.perform(get("/api/restaurants/potasta-roushdy/menu/potasta-roushdy-2/image"))
					.andExpect(status().isOk())
					.andExpect(content().contentType("image/png"))
					.andExpect(content().bytes(input.readAllBytes()));
			}
			assertThatThrownBy(() -> writer.putObject(request -> request.bucket("quickbite-images")
					.key("outside-sample-prefix.png"), RequestBody.fromBytes(new byte[] {1})))
				.isInstanceOfSatisfying(S3Exception.class, ex -> assertThat(ex.statusCode()).isEqualTo(403));
			assertThatThrownBy(() -> reader.putObject(request -> request.bucket("quickbite-images")
					.key("sample-food/forbidden.png"), RequestBody.fromBytes(new byte[] {1})))
				.isInstanceOfSatisfying(S3Exception.class, ex -> assertThat(ex.statusCode()).isEqualTo(403));
		}
	}

	@Test
	void servesARealObjectUsingTheReadOnlyIdentity() throws Exception {
		String key = "integration-test/" + UUID.randomUUID() + ".png";
		byte[] contents = new byte[] {1, 2, 3, 4};
		try (S3Client admin = S3Client.builder()
				.endpointOverride(URI.create(System.getenv("QUICKBITE_TEST_S3_ENDPOINT")))
				.region(Region.US_EAST_1).forcePathStyle(true)
				.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(
						System.getenv("QUICKBITE_TEST_S3_ADMIN_KEY"), System.getenv("QUICKBITE_TEST_S3_ADMIN_SECRET"))))
				.build()) {
			admin.putObject(request -> request.bucket("quickbite-images").key(key).contentType("image/png"),
					RequestBody.fromBytes(contents));
			try {
				jdbc.update("insert into restaurants (id, name, cuisine, location, logo_object_key) values (?, ?, ?, ?, ?)",
						"integration", "Integration", "Test", "Test", key);
				mvc.perform(get("/api/restaurants/integration/logo"))
					.andExpect(status().isOk())
					.andExpect(content().contentType("image/png"))
					.andExpect(content().bytes(contents));
				admin.deleteObject(request -> request.bucket("quickbite-images").key(key));
				mvc.perform(get("/api/restaurants/integration/logo")).andExpect(status().isNotFound());
			}
			finally {
				admin.deleteObject(request -> request.bucket("quickbite-images").key(key));
			}
		}
	}
}
