package net.talaatharb.quickbite.restaurant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class SampleRestaurantPopulatorTests {

	@Nested
	@SpringBootTest
	class WhenFlagIsUndefined {
		@Autowired JdbcTemplate jdbc;
		@Autowired SampleRestaurantPopulator populator;

		@Test
		void populatesSampleDataOnStartupWithoutDuplicatingOrOverwriting() throws Exception {
			assertThat(count()).isEqualTo(28);
			jdbc.update("update restaurants set name = 'Changed' where id = 'jo-sushi-zamalek'");

			populator.run();

			assertThat(count()).isEqualTo(28);
			assertThat(jdbc.queryForObject("select name from restaurants where id = 'jo-sushi-zamalek'", String.class))
				.isEqualTo("Changed");
			assertThat(jdbc.queryForObject("select location from restaurants where id = 'abou-ramy-nasr-city'", String.class))
				.isEqualTo("Nasr City");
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
			assertThat(jdbc.queryForObject("select count(*) from restaurants", Long.class)).isZero();
		}
	}
}
