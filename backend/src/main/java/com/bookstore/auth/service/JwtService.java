package com.bookstore.auth.service;

import java.time.Instant;

import com.bookstore.auth.dto.LoginResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

	private final JwtEncoder encoder;
	private final String issuer;
	private final long expirySeconds;

	public JwtService(JwtEncoder encoder, @Value("${jwt.issuer}") String issuer,
			@Value("${jwt.expiry-seconds}") long expirySeconds) {
		if (issuer.isBlank() || expirySeconds <= 0) {
			throw new IllegalArgumentException("JWT issuer must not be blank and expiry must be positive");
		}
		this.encoder = encoder;
		this.issuer = issuer;
		this.expirySeconds = expirySeconds;
	}

	public LoginResponse generateToken(long userId) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(Long.toString(userId)).issuer(issuer)
				.issuedAt(now).expiresAt(now.plusSeconds(expirySeconds)).build();
		String token = encoder.encode(JwtEncoderParameters.from(
				JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		return new LoginResponse(token, "Bearer", expirySeconds);
	}
}
