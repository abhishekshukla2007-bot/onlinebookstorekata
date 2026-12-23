package com.bookstore.cart.mapper;

import com.bookstore.cart.dto.CartItemResponse;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.entity.CartItem;

import java.math.BigDecimal;
import java.util.List;

public final class CartMapper {

	private CartMapper() {
	}

	public static CartResponse toResponse(Cart cart) {

		return new CartResponse(
			cart.getId(),
			cart.getItems().stream()
				.map(CartMapper::toItemResponse)
				.toList(),
			cart.calculateTotal()
		);
	}

	public static CartResponse emptyCart() {

		return new CartResponse(
			null,
			List.of(),
			BigDecimal.ZERO
		);
	}

	private static CartItemResponse toItemResponse(
		CartItem item) {

		return new CartItemResponse(
			item.getBook().getId(),
			item.getBook().getTitle(),
			item.getBook().getPrice(),
			item.getQuantity(),
			item.calculateSubtotal()
		);
	}
}
