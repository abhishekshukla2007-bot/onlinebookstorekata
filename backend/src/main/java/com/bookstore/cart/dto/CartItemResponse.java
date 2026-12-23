package com.bookstore.cart.dto;

import java.math.BigDecimal;

public record CartItemResponse(Long bookId, String title, BigDecimal price, int quantity, BigDecimal subtotal) {
}
