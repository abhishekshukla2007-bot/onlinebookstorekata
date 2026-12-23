package com.bookstore.order.exception;

public class OrderNotFoundException extends RuntimeException {

	public OrderNotFoundException(long orderId) {
		super("Order not found for ID: " + orderId);
	}
}
