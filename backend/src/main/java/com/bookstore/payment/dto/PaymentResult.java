package com.bookstore.payment.dto;

public record PaymentResult(
	boolean successful,
	String paymentReference) {
}
