package com.bookstore.cart.mapper;

import com.bookstore.cart.dto.CartItemResponse;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.entity.CartItem;

import java.math.BigDecimal;
import java.util.List;

/**
 * Mapper class for converting between Cart entities and DTOs.
 */
public final class CartMapper {

	/**
	 * Private constructor to prevent instantiation of the CartMapper class.
	 */
	private CartMapper() {
	}

	/**
	 * Converts a Cart entity to a CartResponse DTO.
	 *
	 * @param cart the Cart entity to convert
	 * @return the corresponding CartResponse DTO
	 */
	public static CartResponse toResponse(Cart cart) {

		return new CartResponse(
			cart.getId(),
			cart.getItems().stream()
				.map(CartMapper::toItemResponse)
				.toList(),
			cart.calculateTotal()
		);
	}

	/**
	 * Creates an empty CartResponse DTO.
	 *
	 * @return an empty CartResponse DTO
	 */
	public static CartResponse emptyCart() {

		return new CartResponse(
			null,
			List.of(),
			BigDecimal.ZERO
		);
	}

	/**
	 * Converts a CartItem entity to a CartItemResponse DTO.
	 *
	 * @param item the CartItem entity to convert
	 * @return the corresponding CartItemResponse DTO
	 */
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
