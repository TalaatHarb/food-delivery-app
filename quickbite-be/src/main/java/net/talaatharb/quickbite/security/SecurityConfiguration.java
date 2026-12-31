package net.talaatharb.quickbite.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthConverter authConverter) throws Exception {
		var converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(jwt -> authConverter.convert(jwt).getAuthorities());
		return http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(authorize -> authorize
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers("/api/restaurants/**", "/api/features", "/api/features/**", "/api/assistant/chat",
								"/actuator/health", "/actuator/health/**",
								"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.requestMatchers("/api/assistant/messages").authenticated()
						.requestMatchers("/api/orders/**").hasRole("CUSTOMER")
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.anyRequest().denyAll())
				.oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
				.build();
	}

	@Bean
	NimbusJwtDecoder jwtDecoder(
			@Value("${quickbite.security.issuer-uri:https://quickbite-uaa.talaatharb.net/realms/quickbite}") String issuer,
			@Value("${quickbite.security.audience:quickbite-api}") String audience) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(
				issuer.replaceAll("/+$", "") + "/protocol/openid-connect/certs").build();
		OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
		OAuth2TokenValidator<Jwt> audienceValidator = audienceValidator(audience);
		decoder.setJwtValidator(token -> {
			var issuerResult = issuerValidator.validate(token);
			return issuerResult.hasErrors() ? issuerResult : audienceValidator.validate(token);
		});
		return decoder;
	}

	static OAuth2TokenValidator<Jwt> audienceValidator(String audience) {
		return token -> token.getAudience().contains(audience)
				? OAuth2TokenValidatorResult.success()
				: OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Required audience is missing", null));
	}
}
