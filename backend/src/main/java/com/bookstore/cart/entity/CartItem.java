package com.bookstore.cart.entity;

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

import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(
	name = "cart_items",
	uniqueConstraints = @UniqueConstraint(
		name = "UK_CART_ITEMS_CART_BOOK",
		columnNames = {"cart_id", "book_id"}
	)
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CartItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "cart_id", nullable = false)
	private Cart cart;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "book_id", nullable = false)
	private Book book;

	@Column(nullable = false)
	private int quantity;

	public CartItem(Cart cart, Book book, int quantity) {
		this.cart = cart;
		this.book = book;
		updateQuantity(quantity);
	}

	public void updateQuantity(int quantity) {
		if (quantity <= 0) {
			throw new IllegalArgumentException(
				"Quantity must be positive");
		}
		this.quantity = quantity;
	}

	/**
	 * Calculates the subtotal for this cart item.
	 *
	 * @return the subtotal as a BigDecimal
	 */
	public BigDecimal calculateSubtotal() {

		return book.getPrice()
			.multiply(BigDecimal.valueOf(quantity));
	}
}
