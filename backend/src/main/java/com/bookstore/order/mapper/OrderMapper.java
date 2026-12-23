package com.bookstore.order.mapper;

import java.util.Objects;

import com.bookstore.order.dto.OrderItemResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;

public final class OrderMapper {

	private OrderMapper() {
	}

	public static OrderResponse toResponse(Order order) {
		Objects.requireNonNull(order, "order must not be null");
		return new OrderResponse(order.getId(), order.getStatus(), order.getPaymentMethod(),
				order.getPaymentReference(), order.getTotalAmount(), order.getCreatedAt(),
				order.getItems().stream().map(OrderMapper::toItemResponse).toList());
	}

	private static OrderItemResponse toItemResponse(OrderItem item) {
		return new OrderItemResponse(item.getBookId(), item.getBookTitle(), item.getUnitPrice(),
				item.getQuantity(), item.calculateSubtotal());
	}
}
