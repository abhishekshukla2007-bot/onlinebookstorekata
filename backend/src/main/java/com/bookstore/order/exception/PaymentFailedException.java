package com.bookstore.order.exception;

public class PaymentFailedException extends RuntimeException {

	public PaymentFailedException() {
		super("Payment failed");
	}
}
