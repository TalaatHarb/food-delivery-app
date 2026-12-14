package net.talaatharb.quickbite.security;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAudienceValidatorTests {
	@Test
	void requiresTheConfiguredApiAudience() {
		Jwt valid = Jwt.withTokenValue("token").header("alg", "none")
				.audience(List.of("quickbite-api")).build();
		Jwt wrongAudience = Jwt.withTokenValue("token").header("alg", "none")
				.audience(List.of("another-api")).build();

		var validator = SecurityConfiguration.audienceValidator("quickbite-api");

		assertThat(validator.validate(valid).hasErrors()).isFalse();
		assertThat(validator.validate(wrongAudience).hasErrors()).isTrue();
	}
}
