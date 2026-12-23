package com.bookstore.order.exception;

public class EmptyCartException extends RuntimeException {

	public EmptyCartException() {
		super("Cannot checkout an empty cart");
	}
}
