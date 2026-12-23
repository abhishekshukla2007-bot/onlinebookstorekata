package com.bookstore.order.dto;

import com.bookstore.payment.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record CheckoutRequest(
	@NotNull PaymentMethod paymentMethod) {
}
