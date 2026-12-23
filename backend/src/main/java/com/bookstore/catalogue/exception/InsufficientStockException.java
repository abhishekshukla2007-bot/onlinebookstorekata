package com.bookstore.catalogue.exception;

/**
 * Indicates that inventory cannot satisfy a requested book quantity.
 */
public class InsufficientStockException
	extends RuntimeException {

	public InsufficientStockException(Long bookId) {
		super("Insufficient stock for book ID: " + bookId);
	}
}
