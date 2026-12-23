package com.bookstore.payment.strategy;

import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class UpiPaymentStrategy implements PaymentStrategy {

	@Override
	public PaymentMethod getPaymentMethod() {
		return PaymentMethod.UPI;
	}

	@Override
	public PaymentResult processPayment(BigDecimal amount) {
		return new PaymentResult(
			true,
			"UPI-" + UUID.randomUUID());
	}
}
