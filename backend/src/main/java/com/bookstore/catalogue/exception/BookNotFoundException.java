package com.bookstore.catalogue.exception;

public class BookNotFoundException extends RuntimeException {

	public BookNotFoundException(long bookId) {
		super("Book not found for ID: " + bookId);
	}
}
