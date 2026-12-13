package net.talaatharb.quickbite.restaurant;

import java.io.InputStream;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Service
class ImageStore {
	private static final Logger log = LoggerFactory.getLogger(ImageStore.class);
	private static final long MAX_IMAGE_SIZE = 10L * 1024 * 1024;
	private static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/avif");
	private final ObjectProvider<S3Client> clients;
	private final String bucket;

	ImageStore(@Qualifier("s3Client") ObjectProvider<S3Client> clients, @Value("${quickbite.storage.bucket:quickbite-images}") String bucket) {
		this.clients = clients;
		this.bucket = bucket;
	}

	Image read(String key) {
		S3Client client = clients.getIfAvailable();
		if (client == null) throw new StorageUnavailable("Object storage is not configured");
		try {
			ResponseInputStream<GetObjectResponse> stream = client.getObject(request -> request.bucket(bucket).key(key));
			GetObjectResponse metadata = stream.response();
			if (metadata.contentLength() == null || metadata.contentLength() < 0 || metadata.contentLength() > MAX_IMAGE_SIZE
					|| metadata.contentType() == null || !TYPES.contains(metadata.contentType())) {
				stream.abort();
				log.warn("Stored image has an unsupported content type or size");
				throw new InvalidImage();
			}
			return new Image(stream, metadata.contentLength(), MediaType.parseMediaType(metadata.contentType()));
		}
		catch (NoSuchKeyException ex) {
			throw new ImageNotFound();
		}
		catch (S3Exception ex) {
			if (ex.awsErrorDetails() != null && "NoSuchKey".equals(ex.awsErrorDetails().errorCode())) throw new ImageNotFound();
			log.warn("Object storage returned an error: HTTP {}", ex.statusCode(), ex);
			throw new StorageUnavailable("Object storage request failed");
		}
		catch (SdkClientException ex) {
			log.warn("Object storage request failed", ex);
			throw new StorageUnavailable("Object storage request failed");
		}
	}

	record Image(InputStream data, long length, MediaType type) {}
	static class ImageNotFound extends RuntimeException {}
	static class InvalidImage extends RuntimeException {}
	static class StorageUnavailable extends RuntimeException {
		StorageUnavailable(String message) { super(message); }
	}
}
