package net.talaatharb.quickbite.security;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthConverterTests {
	@Test
	void convertsOnlyStringKeycloakRealmRolesToSpringAuthorities() {
		Jwt jwt = Jwt.withTokenValue("token")
				.header("alg", "none")
				.subject("customer")
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(60))
				.claim("realm_access", Map.of("roles", List.of("CUSTOMER", "RESTAURANT_STAFF", 7)))
				.build();

		var authentication = new JwtAuthConverter().convert(jwt);

		assertThat(authentication.getAuthorities())
				.extracting("authority")
				.containsExactlyInAnyOrder("ROLE_CUSTOMER", "ROLE_RESTAURANT_STAFF");
	}
}
