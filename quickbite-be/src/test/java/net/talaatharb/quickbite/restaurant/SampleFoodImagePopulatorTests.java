package net.talaatharb.quickbite.restaurant;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.type.TypeReference;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@Transactional
class SampleFoodImagePopulatorTests {
	@Autowired JdbcTemplate jdbc;
	@Autowired JsonMapper json;
	private S3Client client;
	private SampleFoodImagePopulator populator;

	@BeforeEach
	void setup() {
		client = mock(S3Client.class);
		var beans = new StaticListableBeanFactory();
		beans.addBean("writer", client);
		populator = new SampleFoodImagePopulator(beans.getBeanProvider(S3Client.class), jdbc, json, "quickbite-images");
		jdbc.update("delete from menu_items");
		jdbc.update("delete from restaurants");
		jdbc.update("insert into restaurants (id, name, cuisine, location) values ('test', 'Test', 'Test', 'Test')");
		for (String id : new String[] {"potasta-roushdy-2", "jo-sushi-zamalek-1", "tacos-nasr-city-1"}) {
			jdbc.update("""
					insert into menu_items (id, restaurant_id, name, category, price_minor, currency, sample_data)
					values (?, 'test', 'Test', 'Test', 100, 'EGP', true)""", id);
		}
		jdbc.update("update menu_items set image_object_key = 'custom/sushi.png' where id = 'jo-sushi-zamalek-1'");
		jdbc.update("update menu_items set sample_data = false where id = 'tacos-nasr-city-1'");
	}

	@Test
	void uploadsGeneratedAssetsAndLinksOnlySampleItemsWithoutReplacingCustomImages() throws Exception {
		populator.run();
		assertThat(jdbc.queryForObject("select image_object_key from menu_items where id = 'potasta-roushdy-2'", String.class))
			.startsWith("sample-food/");
		assertThat(jdbc.queryForObject("select image_object_key from menu_items where id = 'jo-sushi-zamalek-1'", String.class))
			.isEqualTo("custom/sushi.png");
		assertThat(jdbc.queryForObject("select image_object_key from menu_items where id = 'tacos-nasr-city-1'", String.class)).isNull();
		verify(client, times(35)).putObject(any(PutObjectRequest.class), any(RequestBody.class));
		populator.run();
		assertThat(jdbc.queryForObject("select count(*) from menu_items", Long.class)).isEqualTo(3);
		verify(client, times(70)).putObject(any(PutObjectRequest.class), any(RequestBody.class));
	}

	@Test
	void configuresDistinctReaderAndSampleWriterWithTheDefaultEnabledFlag() {
		new ApplicationContextRunner().withUserConfiguration(StorageConfiguration.class, ImageStore.class)
			.withPropertyValues("quickbite.storage.endpoint=http://127.0.0.1:18333",
				"quickbite.storage.access-key=reader", "quickbite.storage.secret-key=reader-secret",
				"quickbite.storage.sample-access-key=sample", "quickbite.storage.sample-secret-key=sample-secret")
			.run(context -> {
				assertThat(context).hasNotFailed().hasBean("s3Client").hasBean("sampleImageS3Client");
				assertThat(context.getBean(ImageStore.class)).isNotNull();
				assertThat(context.getBean("s3Client")).isNotSameAs(context.getBean("sampleImageS3Client"));
			});
	}

	@Test
	void manifestCoversEveryFoodItemWithAReadableGeneratedImage() throws Exception {
		List<SampleFoodImagePopulator.SampleImage> images;
		List<SampleRestaurantPopulator.SampleDetails> restaurants;
		try (var input = new ClassPathResource("data/sample-food-images.json").getInputStream()) {
			images = json.readValue(input, new TypeReference<List<SampleFoodImagePopulator.SampleImage>>() {});
		}
		try (var input = new ClassPathResource("data/sample-restaurant-details.json").getInputStream()) {
			restaurants = json.readValue(input, new TypeReference<List<SampleRestaurantPopulator.SampleDetails>>() {});
		}
		Set<String> expected = restaurants.stream().flatMap(r -> r.menu().stream())
			.filter(item -> !item.name().equals("Charging cable")).map(SampleRestaurantPopulator.SampleMenuItem::id)
			.collect(Collectors.toSet());
		List<String> actual = images.stream().flatMap(image -> image.menuItemIds().stream()).toList();
		assertThat(images).hasSize(35);
		assertThat(actual).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(expected);
		for (var image : images) {
			try (var input = new ClassPathResource(image.resource()).getInputStream()) {
				var png = ImageIO.read(input);
				assertThat(png).isNotNull();
				assertThat(png.getWidth()).isEqualTo(512);
				assertThat(png.getHeight()).isEqualTo(512);
			}
		}
	}

	@Test
	void failsWithoutStorageOrOnUploadFailureWithoutLinkingUnstoredImages() {
		doReturn(PutObjectResponse.builder().build()).doThrow(SdkClientException.create("offline"))
			.when(client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
		assertThatThrownBy(() -> populator.run()).isInstanceOf(SdkClientException.class);
		assertThat(jdbc.queryForObject("select image_object_key from menu_items where id = 'potasta-roushdy-2'", String.class)).isNull();
		verify(client, times(2)).putObject(any(PutObjectRequest.class), any(RequestBody.class));
		var empty = new StaticListableBeanFactory();
		var unconfigured = new SampleFoodImagePopulator(empty.getBeanProvider(S3Client.class), jdbc, json, "quickbite-images");
		assertThatThrownBy(() -> unconfigured.run()).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("sample image");
	}
}
