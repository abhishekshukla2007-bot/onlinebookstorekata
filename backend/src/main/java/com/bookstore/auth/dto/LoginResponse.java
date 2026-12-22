package com.bookstore.auth.dto;

/**
 * Access token response with expiry duration in seconds.
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
}
