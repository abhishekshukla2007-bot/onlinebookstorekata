package com.bookstore.payment.service;

import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.factory.PaymentStrategyFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class PaymentService {

	private final PaymentStrategyFactory paymentStrategyFactory;

	/**
	 * Processes a payment through the selected strategy after validating the amount.
	 * The configured CARD and UPI strategies simulate successful payments.
	 */
	public PaymentResult processPayment(
		PaymentMethod method, BigDecimal amount) {
		if (amount == null || amount.signum() <= 0) {
			throw new InvalidRequestException(
				"Payment amount must be positive");
		}

		return paymentStrategyFactory
			.getStrategy(method)
			.processPayment(amount);
	}
}
