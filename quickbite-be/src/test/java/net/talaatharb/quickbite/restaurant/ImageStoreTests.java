package net.talaatharb.quickbite.restaurant;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ImageStoreTests {
	private S3Client client;
	private ImageStore store;

	@BeforeEach
	void setup() {
		client = mock(S3Client.class);
		var beans = new StaticListableBeanFactory();
		beans.addBean("s3", client);
		store = new ImageStore(beans.getBeanProvider(S3Client.class), "quickbite-images");
	}

	@Test
	void readsAllowedImages() throws Exception {
		when(client.getObject(anyRequest())).thenReturn(response("image/png", 3L));
		ImageStore.Image image = store.read("a.png");
		assertThat(image.type().toString()).isEqualTo("image/png");
		assertThat(image.length()).isEqualTo(3);
		assertThat(image.data().readAllBytes()).containsExactly(1, 2, 3);
		image.data().close();
	}

	@Test
	void rejectsMissingTypesUnsafeTypesAndOversizedImages() {
		for (ResponseInputStream<GetObjectResponse> response : List.of(
				response(null, 3L), response("image/svg+xml", 3L), response("image/png", 11L * 1024 * 1024))) {
			when(client.getObject(anyRequest())).thenReturn(response);
			assertThatThrownBy(() -> store.read("bad")).isInstanceOf(ImageStore.InvalidImage.class);
		}
	}

	@Test
	void reportsMissingAndUnavailableStorage() {
		when(client.getObject(anyRequest())).thenThrow(NoSuchKeyException.builder().message("missing").build());
		assertThatThrownBy(() -> store.read("missing")).isInstanceOf(ImageStore.ImageNotFound.class);
		doThrow(SdkClientException.create("unavailable")).when(client).getObject(anyRequest());
		assertThatThrownBy(() -> store.read("error")).isInstanceOf(ImageStore.StorageUnavailable.class);
		var beans = new StaticListableBeanFactory();
		var unconfigured = new ImageStore(beans.getBeanProvider(S3Client.class), "quickbite-images");
		assertThatThrownBy(() -> unconfigured.read("image")).isInstanceOf(ImageStore.StorageUnavailable.class);
	}

	private Consumer<GetObjectRequest.Builder> anyRequest() {
		return any();
	}

	private ResponseInputStream<GetObjectResponse> response(String type, long size) {
		return new ResponseInputStream<>(GetObjectResponse.builder().contentType(type).contentLength(size).build(),
				AbortableInputStream.create(new ByteArrayInputStream(new byte[] {1, 2, 3})));
	}
}
