package com.bookstore.catalogue.exception;

/**
 * Indicates that inventory cannot satisfy a requested book quantity.
 */
public class InsufficientStockException
	extends RuntimeException {

	/**
	 * Creates a failure identifying the book with insufficient inventory.
	 *
	 * @param bookId identifier of the book that cannot be supplied
	 */
	public InsufficientStockException(Long bookId) {
		super("Insufficient stock for book ID: " + bookId);
	}
}
