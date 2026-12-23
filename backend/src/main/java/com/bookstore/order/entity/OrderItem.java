package com.bookstore.order.entity;

import java.math.BigDecimal;

import com.bookstore.catalogue.entity.Book;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "order_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "order_id", nullable = false, updatable = false)
	private Order order;

	@Column(name = "book_id", nullable = false, updatable = false)
	private Long bookId;

	@Column(name = "book_title", nullable = false, updatable = false)
	private String bookTitle;

	@Column(name = "unit_price", nullable = false, updatable = false, precision = 12, scale = 2)
	private BigDecimal unitPrice;

	@Column(nullable = false, updatable = false)
	private int quantity;

	@Builder
	private OrderItem(Book book, int quantity) {
		if (book == null || book.getId() == null || book.getId() <= 0
				|| book.getTitle() == null || book.getTitle().isBlank()) {
			throw new IllegalArgumentException("Book must have an ID and title");
		}
		if (quantity <= 0) {
			throw new IllegalArgumentException("Quantity must be positive");
		}
		if (book.getPrice() == null || book.getPrice().signum() <= 0) {
			throw new IllegalArgumentException("Price must be positive");
		}
		this.bookId = book.getId();
		this.bookTitle = book.getTitle();
		this.unitPrice = book.getPrice();
		this.quantity = quantity;
	}

	void attachTo(Order order) {
		if (this.order != null) {
			throw new IllegalArgumentException("Order item already belongs to an order");
		}
		this.order = order;
	}

	public BigDecimal calculateSubtotal() {
		return unitPrice.multiply(
			BigDecimal.valueOf(quantity));
	}
}
