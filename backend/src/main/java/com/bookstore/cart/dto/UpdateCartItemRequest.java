package com.bookstore.cart.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Represents a request to update the quantity of an item in the shopping cart.
 *
 * @param quantity the new quantity of the item
 */
public record UpdateCartItemRequest(

	/**
	 * The new quantity of the item in the cart.
	 * Must be a positive number and cannot be null.
	 */
	@NotNull
	@Positive
	Integer quantity
) {
}
