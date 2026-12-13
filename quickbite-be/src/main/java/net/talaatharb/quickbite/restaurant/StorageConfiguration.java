package net.talaatharb.quickbite.restaurant;

import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "quickbite.storage.endpoint")
class StorageConfiguration {
	@Bean(destroyMethod = "close")
	@Primary
	S3Client s3Client(@Value("${quickbite.storage.endpoint}") URI endpoint,
			@Value("${quickbite.storage.access-key}") String accessKey,
			@Value("${quickbite.storage.secret-key}") String secretKey,
			@Value("${quickbite.storage.region:us-east-1}") String region) {
		return createClient(endpoint, accessKey, secretKey, region);
	}

	@Bean(destroyMethod = "close")
	@ConditionalOnProperty(name = "quickbite.populate-test-data", havingValue = "true", matchIfMissing = true)
	S3Client sampleImageS3Client(@Value("${quickbite.storage.endpoint}") URI endpoint,
			@Value("${quickbite.storage.sample-access-key}") String accessKey,
			@Value("${quickbite.storage.sample-secret-key}") String secretKey,
			@Value("${quickbite.storage.region:us-east-1}") String region) {
		return createClient(endpoint, accessKey, secretKey, region);
	}

	private S3Client createClient(URI endpoint, String accessKey, String secretKey, String region) {
		if (!("http".equals(endpoint.getScheme()) || "https".equals(endpoint.getScheme()))
				|| endpoint.getHost() == null || accessKey.isBlank() || secretKey.isBlank()) {
			throw new IllegalArgumentException("Invalid object storage endpoint or credentials");
		}
		return S3Client.builder().endpointOverride(endpoint).region(Region.of(region))
				.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
				.forcePathStyle(true)
				.overrideConfiguration(config -> config.apiCallAttemptTimeout(Duration.ofSeconds(10))
						.apiCallTimeout(Duration.ofSeconds(15)))
				.build();
	}
}
