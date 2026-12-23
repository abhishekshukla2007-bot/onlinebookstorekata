package com.bookstore.cart.exception;

public class CartItemNotFoundException extends RuntimeException {

	public CartItemNotFoundException(long bookId) {
		super("Cart item not found for book ID: " + bookId);
	}
}
