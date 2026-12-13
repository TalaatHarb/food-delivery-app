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
		var schema = new ResourceDatabasePopulator(new ClassPathResource("schema.sql"));
		schema.execute(source);
		schema.execute(source);
		assertThat(jdbc.queryForObject("select name from restaurants where id = 'old'", String.class)).isEqualTo("Existing");
		assertThat(jdbc.queryForObject("select sample_data from restaurants where id = 'old'", Boolean.class)).isFalse();
		assertThat(jdbc.queryForObject("select count(*) from menu_items", Long.class)).isZero();
	}
}
