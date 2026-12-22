package com.bookstore.auth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import com.bookstore.auth.service.JwtService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;

class JwtServiceTest {

	private final JwtConfig config = new JwtConfig();
	private JwtEncoder encoder;
	private JwtDecoder decoder;
	private JwtService service;

	@BeforeEach
	void setUp() {
		var key = config.jwtSigningKey("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
		encoder = config.jwtEncoder(key);
		decoder = config.jwtDecoder(key, "bookstore");
		service = new JwtService(encoder, "bookstore", 3600);
	}

	@Test
	void generatesSignedTokenWithExpectedClaims() {
		Instant before = Instant.now().minusSeconds(1);
		var response = service.generateToken(42L);
		var jwt = decoder.decode(response.accessToken());
		assertEquals("HS256", jwt.getHeaders().get("alg"));
		assertEquals("42", jwt.getSubject());
		assertEquals("bookstore", jwt.getClaimAsString("iss"));
		assertTrue(jwt.getIssuedAt().isAfter(before));
		assertEquals(jwt.getIssuedAt().plusSeconds(3600), jwt.getExpiresAt());
		assertEquals("Bearer", response.tokenType());
		assertEquals(3600, response.expiresIn());
	}

	@Test
	void rejectsIncorrectSignature() {
		var otherKey = config.jwtSigningKey("AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=");
		var otherDecoder = config.jwtDecoder(otherKey, "bookstore");
		assertThrows(JwtException.class, () -> otherDecoder.decode(service.generateToken(42L).accessToken()));
	}

	@Test
	void rejectsWrongIssuer() {
		assertThrows(JwtException.class,
				() -> decoder.decode(new JwtService(encoder, "other", 3600).generateToken(42L).accessToken()));
	}

	@Test
	void rejectsExpiredToken() {
		Instant past = Instant.now().minusSeconds(3600);
		var claims = JwtClaimsSet.builder().subject("42").issuer("bookstore")
				.issuedAt(past).expiresAt(past.plusSeconds(60)).build();
		String token = encoder.encode(JwtEncoderParameters.from(
				JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		assertThrows(JwtException.class, () -> decoder.decode(token));
	}

	@Test
	void rejectsInvalidConfiguration() {
		assertThrows(IllegalArgumentException.class, () -> config.jwtSigningKey("invalid-base64!"));
		assertThrows(IllegalArgumentException.class, () -> config.jwtSigningKey("AA=="));
		assertThrows(IllegalArgumentException.class, () -> new JwtService(encoder, "bookstore", 0));
		assertThrows(IllegalArgumentException.class, () -> new JwtService(encoder, "", 3600));
	}
}
