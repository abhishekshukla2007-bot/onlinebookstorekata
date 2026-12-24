package com.bookstore.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class SecurityConfigTest {

	private final SecurityConfig config = new SecurityConfig();

	@Test
	void emptyAllowlistDoesNotAllowAnyOrigin() {
		var cors = config.corsConfigurationSource("").getCorsConfiguration(new MockHttpServletRequest("GET", "/"));

		assertEquals(List.of(), cors.getAllowedOrigins());
	}

	@Test
	void rejectsWildcardOrigins() {
		assertThrows(IllegalArgumentException.class, () -> config.corsConfigurationSource("*"));
		assertThrows(IllegalArgumentException.class,
				() -> config.corsConfigurationSource("https://*.example.com"));
	}
}
