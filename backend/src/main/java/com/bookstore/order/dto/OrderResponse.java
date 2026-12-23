package com.bookstore.order.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.bookstore.order.enums.OrderStatus;
import com.bookstore.payment.enums.PaymentMethod;

public record OrderResponse(Long id, OrderStatus status, PaymentMethod paymentMethod, String paymentReference,
		BigDecimal totalAmount, Instant createdAt, List<OrderItemResponse> items) {

	public OrderResponse {
		items = List.copyOf(items);
	}
}
