package com.bookstore.payment.strategy;

import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;

import java.math.BigDecimal;

/**
 * Payment processor selected by {@link com.bookstore.payment.service.PaymentService},
 * which validates the amount before invoking a strategy.
 */
public interface PaymentStrategy {

	PaymentMethod getPaymentMethod();

	PaymentResult processPayment(BigDecimal amount);
}
