package net.talaatharb.quickbite.restaurant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import software.amazon.awssdk.services.s3.S3Client;

class SampleRestaurantPopulatorTests {

	@Nested
	@SpringBootTest
	class WhenFlagIsUndefined {
		@Autowired JdbcTemplate jdbc;
		@Autowired SampleRestaurantPopulator populator;
		@MockitoBean(name = "sampleImageS3Client") S3Client writer;

		@Test
		void refreshesSampleDataWithoutDuplicatingIt() throws Exception {
			assertThat(count()).isEqualTo(28);
			jdbc.update("update restaurants set name = 'Changed' where id = 'jo-sushi-zamalek'");
			jdbc.update("update menu_items set name = 'Changed' where restaurant_id = 'jo-sushi-zamalek'");
			jdbc.update("update restaurants set logo_object_key = 'logos/sample.png' where id = 'jo-sushi-zamalek'");
			jdbc.update("update menu_items set image_object_key = 'food/sample.png' where id = 'jo-sushi-zamalek-1'");
			jdbc.update("""
					insert into menu_items (id, restaurant_id, name, category, price_minor, currency, sample_data)
					values ('obsolete', 'jo-sushi-zamalek', 'Obsolete', 'Test', 1, 'EGP', true)""");
			jdbc.update("""
					insert into menu_items (id, restaurant_id, name, category, price_minor, currency)
					values ('custom', 'jo-sushi-zamalek', 'Custom', 'Test', 1, 'EGP')""");

			populator.run();

			assertThat(count()).isEqualTo(28);
			assertThat(jdbc.queryForObject("select name from restaurants where id = 'jo-sushi-zamalek'", String.class))
				.isEqualTo("Jo Sushi - Zamalek");
			assertThat(jdbc.queryForObject("select location from restaurants where id = 'abou-ramy-nasr-city'", String.class))
				.isEqualTo("Nasr City");
			assertThat(jdbc.queryForObject("select count(distinct restaurant_id) from menu_items", Long.class)).isEqualTo(28);
			assertThat(jdbc.queryForObject("select count(*) from menu_items where name = 'Changed'", Long.class)).isZero();
			assertThat(jdbc.queryForObject("select count(*) from menu_items where id = 'obsolete'", Long.class)).isZero();
			assertThat(jdbc.queryForObject("select count(*) from menu_items where id = 'custom'", Long.class)).isEqualTo(1);
			assertThat(jdbc.queryForObject("select logo_object_key from restaurants where id = 'jo-sushi-zamalek'", String.class)).isEqualTo("logos/sample.png");
			assertThat(jdbc.queryForObject("select image_object_key from menu_items where id = 'jo-sushi-zamalek-1'", String.class)).isEqualTo("food/sample.png");
			assertThat(jdbc.queryForObject("select count(distinct opening_hours) from restaurants", Long.class)).isGreaterThan(1);
			assertThat(jdbc.queryForObject("select ordering_enabled from restaurants where id = 'jo-sushi-zamalek'", Boolean.class)).isTrue();
			assertThat(jdbc.queryForObject("select governorate from restaurants where id = 'jo-sushi-zamalek'", String.class)).isEqualTo("Cairo");
			assertThat(jdbc.queryForObject("select delivery_fee_minor from restaurants where id = 'jo-sushi-zamalek'", Long.class)).isEqualTo(3000L);
			assertThat(jdbc.queryForObject("select count(*) from restaurant_delivery_areas where restaurant_id = 'jo-sushi-zamalek'", Long.class)).isEqualTo(2L);
			assertThat(jdbc.queryForObject("select delivery_fee_minor from restaurants where id = 'taboon-zamalek'", Long.class)).isNull();
		}

		private Long count() {
			return jdbc.queryForObject("select count(*) from restaurants", Long.class);
		}
	}

	@Nested
	@SpringBootTest(properties = "quickbite.populate-test-data=false")
	class WhenFlagIsDisabled {
		@Autowired JdbcTemplate jdbc;
		@Autowired ApplicationContext context;

		@Test
		void leavesCatalogEmpty() {
			assertThat(context.getBeansOfType(SampleRestaurantPopulator.class)).isEmpty();
			assertThat(context.getBeansOfType(SampleFoodImagePopulator.class)).isEmpty();
			assertThat(jdbc.queryForObject("select count(*) from restaurants", Long.class)).isZero();
		}
	}
}
