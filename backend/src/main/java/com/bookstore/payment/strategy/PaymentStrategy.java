package com.bookstore.payment.strategy;

import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;

import java.math.BigDecimal;

public interface PaymentStrategy {

	PaymentMethod getPaymentMethod();

	PaymentResult processPayment(BigDecimal amount);
}
