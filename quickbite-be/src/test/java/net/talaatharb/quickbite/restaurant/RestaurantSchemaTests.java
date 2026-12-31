package net.talaatharb.quickbite.restaurant;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static org.assertj.core.api.Assertions.assertThat;

class RestaurantSchemaTests {
	@Test
	void upgradesExistingCatalogWithoutLosingRowsAndCanRunTwice() {
		var source = new DriverManagerDataSource("jdbc:h2:mem:schema-upgrade;DB_CLOSE_DELAY=-1", "sa", "");
		var jdbc = new JdbcTemplate(source);
		jdbc.execute("create table restaurants (id varchar(36) primary key, name varchar(200) not null, cuisine varchar(200) not null, location varchar(200) not null)");
		jdbc.update("insert into restaurants values ('old', 'Existing', 'Italian', 'Cairo')");
		jdbc.execute("""
				create table menu_items (id varchar(80) primary key, restaurant_id varchar(36) not null,
				name varchar(200) not null, category varchar(200) not null, description varchar(1000),
				price_minor integer not null, currency varchar(3) not null, image_url varchar(1000),
				sample_data boolean not null default false)""");
		jdbc.update("insert into menu_items (id, restaurant_id, name, category, price_minor, currency) values ('dish', 'old', 'Dish', 'Main', 100, 'EGP')");
		jdbc.execute("create table feature_flags (name varchar(100) primary key, enabled boolean not null, updated_at timestamp with time zone default current_timestamp not null)");
		jdbc.update("insert into feature_flags (name, enabled) values ('AI_ASISTANT', true)");
		var schema = new ResourceDatabasePopulator(new ClassPathResource("schema.sql"));
		schema.execute(source);
		schema.execute(source);
		assertThat(jdbc.queryForObject("select name from restaurants where id = 'old'", String.class)).isEqualTo("Existing");
		assertThat(jdbc.queryForObject("select sample_data from restaurants where id = 'old'", Boolean.class)).isFalse();
		assertThat(jdbc.queryForObject("select name from menu_items where id = 'dish'", String.class)).isEqualTo("Dish");
		assertThat(jdbc.queryForObject("select image_object_key from menu_items where id = 'dish'", String.class)).isNull();
		assertThat(jdbc.queryForList("select name from feature_flags where enabled", String.class)).containsExactly("AI_ASSISTANT");
	}
}
