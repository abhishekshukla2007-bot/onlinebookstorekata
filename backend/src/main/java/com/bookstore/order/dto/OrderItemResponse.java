package com.bookstore.order.dto;

import java.math.BigDecimal;

public record OrderItemResponse(Long bookId, String title, BigDecimal price, int quantity, BigDecimal subtotal) {
}
