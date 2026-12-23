package com.bookstore.cart.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Represents a request to update the quantity of an item in the shopping cart.
 *
 * @param quantity the new quantity of the item
 */
public record UpdateCartItemRequest(

	@NotNull
	@Positive
	Integer quantity
) {
}
