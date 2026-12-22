package com.bookstore.catalogue.dto;

import java.math.BigDecimal;

public record BookResponse(Long id, String isbn, String title, String author, BigDecimal price, int availableStock) {
}
