package net.talaatharb.quickbite.restaurant;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "QUICKBITE_S3_INTEGRATION_TEST", matches = "true")
@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class ObjectStorageIntegrationTests {
	@Autowired JdbcTemplate jdbc;
	@Autowired MockMvc mvc;

	@DynamicPropertySource
	static void storageProperties(DynamicPropertyRegistry registry) {
		registry.add("quickbite.storage.endpoint", () -> System.getenv("QUICKBITE_TEST_S3_ENDPOINT"));
		registry.add("quickbite.storage.access-key", () -> System.getenv("QUICKBITE_TEST_S3_READER_KEY"));
		registry.add("quickbite.storage.secret-key", () -> System.getenv("QUICKBITE_TEST_S3_READER_SECRET"));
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
