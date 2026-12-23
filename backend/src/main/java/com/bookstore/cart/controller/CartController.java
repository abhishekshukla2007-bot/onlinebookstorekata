package com.bookstore.cart.controller;

import com.bookstore.cart.dto.CartItemRequest;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.dto.UpdateCartItemRequest;
import com.bookstore.cart.service.CartService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
@RequiredArgsConstructor
public class CartController {

	private final CartService service;

	@GetMapping
	public CartResponse getCart(@AuthenticationPrincipal Jwt jwt) {
		return service.getCart(Long.valueOf(jwt.getSubject()));
	}

	@PostMapping("/items")
	public CartResponse addItem(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CartItemRequest request) {
		return service.addItem(Long.valueOf(jwt.getSubject()), request);
	}

	@PutMapping("/items/{bookId}")
	public CartResponse updateItem(@AuthenticationPrincipal Jwt jwt,
			@PathVariable("bookId") @Positive Long bookId, @Valid @RequestBody UpdateCartItemRequest request) {
		return service.updateItem(Long.valueOf(jwt.getSubject()), bookId, request);
	}

	@DeleteMapping("/items/{bookId}")
	public CartResponse removeItem(@AuthenticationPrincipal Jwt jwt,
			@PathVariable("bookId") @Positive Long bookId) {
		return service.removeItem(Long.valueOf(jwt.getSubject()), bookId);
	}
}
