package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.auth.service.JwtService;
import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.repository.CartRepository;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "CORS_ALLOWED_ORIGINS=")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JwtSecurityIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private JwtDecoder decoder;

	@Autowired
	private JwtEncoder encoder;

	@Autowired
	private UserRepository repository;

	@Autowired
	private CartRepository cartRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Value("${jwt.issuer}")
	private String issuer;

	@Value("${jwt.expiry-seconds}")
	private long expirySeconds;

	@Test
	void noConfiguredOriginsRejectCrossOriginRequests() throws Exception {
		mockMvc.perform(options("/api/v1/orders")
						.header(HttpHeaders.ORIGIN, "https://shop.example.com")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@Test
	void loginIssuesVerifiableTokenForPersistedUser() throws Exception {
		User user = repository.saveAndFlush(new User("Login Reader", "jwt-login@example.com",
				passwordEncoder.encode("password123")));
		try {
			Cart cart = cartRepository.saveAndFlush(new Cart(user));
			var result = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
							.content("{\"email\":\"JWT-LOGIN@EXAMPLE.COM\",\"password\":\"password123\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.tokenType").value("Bearer"))
					.andExpect(jsonPath("$.expiresIn").value(expirySeconds))
					.andExpect(jsonPath("$.password").doesNotExist())
					.andExpect(jsonPath("$.passwordHash").doesNotExist())
					.andReturn();
			String token = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
			var jwt = decoder.decode(token);
			assertEquals(user.getId().toString(), jwt.getSubject());
			assertEquals(issuer, jwt.getClaimAsString("iss"));
			assertEquals(jwt.getIssuedAt().plusSeconds(expirySeconds), jwt.getExpiresAt());
			mockMvc.perform(get("/api/v1/cart").header("Authorization", "Bearer " + token))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.id").value(cart.getId()));
			assertNull(result.getRequest().getSession(false));

			mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
							.content("{\"email\":\"jwt-login@example.com\",\"password\":\"wrong-password\"}"))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.detail").value("Invalid credentials."));
		}
		finally {
			cartRepository.findByUserId(user.getId()).ifPresent(cartRepository::delete);
			repository.deleteById(user.getId());
		}
	}

	@Test
	void unknownEmailReturnsGenericInvalidCredentials() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"missing-login@example.com\",\"password\":\"password123\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value("Invalid credentials."));
	}

	@ParameterizedTest
	@ValueSource(strings = { "expired", "signature", "issuer" })
	void securityFilterRejectsInvalidSignedTokens(String failure) throws Exception {
		Instant now = Instant.now();
		var claims = JwtClaimsSet.builder().subject("42")
				.issuer(failure.equals("issuer") ? "incorrect-issuer" : issuer)
				.issuedAt(now.minusSeconds(3600))
				.expiresAt(failure.equals("expired") ? now.minusSeconds(120) : now.plusSeconds(3600))
				.build();
		JwtEncoder signingEncoder = encoder;
		if (failure.equals("signature")) {
			byte[] otherKey = new byte[32];
			java.util.Arrays.fill(otherKey, (byte) 7);
			signingEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(
					new SecretKeySpec(otherKey, "HmacSHA256")));
		}
		String token = signingEncoder.encode(JwtEncoderParameters.from(
				JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		mockMvc.perform(get("/api/v1/cart").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void healthIsPublic() throws Exception {
		mockMvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void bearerTokenAuthenticatesWithoutCreatingSession() throws Exception {
		User user = repository.saveAndFlush(new User("Bearer Reader", "jwt-bearer@example.com", "password-hash"));
		try {
			Cart cart = cartRepository.saveAndFlush(new Cart(user));
			var result = mockMvc.perform(get("/api/v1/cart")
							.header("Authorization", "Bearer " + jwtService.generateToken(user.getId()).accessToken()))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.id").value(cart.getId()))
					.andReturn();
			assertNull(result.getRequest().getSession(false));
			mockMvc.perform(get("/api/v1/cart")).andExpect(status().isUnauthorized());
		}
		finally {
			cartRepository.findByUserId(user.getId()).ifPresent(cartRepository::delete);
			repository.deleteById(user.getId());
		}
	}

	@Test
	void rejectsInvalidBearerTokenAndBasicAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/cart").header("Authorization", "Bearer invalid-token"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/cart").header("Authorization", "Basic dXNlcjpwYXNzd29yZA=="))
				.andExpect(status().isUnauthorized());
	}

}
