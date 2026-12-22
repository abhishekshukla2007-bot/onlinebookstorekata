
package com.bookstore.catalogue.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.bookstore.catalogue.exception.InsufficientStockException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "books")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Book {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(nullable = false, unique = true, length = 13)
	private String isbn;
	@Column(nullable = false, length = 255)
	private String title;
	@Column(nullable = false, length = 255)
	private String author;
	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal price;
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;
	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;
	@Column(name = "available_stock", nullable = false)
	private int availableStock;

	/**
	 * Constructs a new Book instance with the specified details.
	 *
	 * @param id     the unique identifier of the book
	 * @param isbn   the International Standard Book Number of the book
	 * @param title  the title of the book
	 * @param author the author of the book
	 * @param price  the price of the book
	 */
	public Book(String isbn, String title, String author, BigDecimal price, int availableStock) {
		this.isbn = isbn;
		this.title = title;
		this.author = author;
		this.price = price;
		this.availableStock = availableStock;
	}

	public void deductStock(int quantity) {

		if (quantity <= 0) {
			throw new IllegalArgumentException(
				"Quantity must be positive");
		}

		if (!hasSufficientStock(quantity)) {
			throw new InsufficientStockException(id);
		}

		availableStock -= quantity;
	}

	/**
	 * Checks if the book has sufficient stock for the requested quantity.
	 *
	 * @param quantity the requested quantity
	 * @return true if the book has sufficient stock, false otherwise
	 */
	public boolean hasSufficientStock(int quantity) {
		return quantity > 0 && availableStock >= quantity;
	}
}
