package com.bookstore.cart.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.cart.exception.CartItemNotFoundException;
import com.bookstore.catalogue.entity.Book;

import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.common.exception.InvalidRequestException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "carts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Cart {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, unique = true)
	private User user;

	@OneToMany(mappedBy = "cart", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
	private List<CartItem> items = new ArrayList<>();

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	public Cart(User user) {
		this.user = user;
	}

	/**
	 * Adds a positive quantity, increasing the existing quantity for a duplicate book.
	 * Rejects quantities exceeding available stock without changing the cart.
	 */
	public void addItem(Book book, int quantity) {
		if (quantity <= 0) {
			throw new InvalidRequestException(
				"Quantity must be positive");
		}

		for (CartItem item : items) {
			if (item.getBook().getId().equals(book.getId())) {
				try {
					int combinedQuantity = Math.addExact(item.getQuantity(), quantity);
					if (!book.hasSufficientStock(combinedQuantity)) {
						throw new InsufficientStockException(book.getId());
					}
					item.updateQuantity(combinedQuantity);
				} catch (ArithmeticException exception) {
					throw new InvalidRequestException(
						"Requested quantity is too large");
				}
				return;
			}
		}

		if (!book.hasSufficientStock(quantity)) {
			throw new InsufficientStockException(book.getId());
		}
		items.add(new CartItem(this, book, quantity));
	}

	/**
	 * Replaces an existing item's quantity with a positive value.
	 */
	public void updateItem(Long bookId, int quantity) {
		CartItem item = findItem(bookId);
		if (quantity <= 0) {
			throw new InvalidRequestException(
				"Quantity must be positive");
		}

		if (!item.getBook().hasSufficientStock(quantity)) {
			throw new InsufficientStockException(bookId);
		}

		item.updateQuantity(quantity);
	}

	/**
	 * Removes an existing item, allowing persistence to delete the orphan.
	 */
	public void removeItem(Long bookId) {
		items.remove(findItem(bookId));
	}

	public void clear() {
		items.clear();
	}

	public boolean isEmpty() {
		return items.isEmpty();
	}

	private CartItem findItem(Long bookId) {
		return items.stream()
				.filter(item -> bookId.equals(item.getBook().getId()))
				.findFirst()
				.orElseThrow(() -> new CartItemNotFoundException(bookId));
	}

	/**
	 * Calculates the total price of all items in the cart.
	 *
	 * @return the total price as a BigDecimal
	 */
	public BigDecimal calculateTotal() {

		return items.stream()
			.map(CartItem::calculateSubtotal)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/**
	 * Overriding the Lombok getItems which exposes the mutable list directly
	 * prevents callers from bypassing the domain methods and their validations
	 *
	 * @return the list of Items in Cart
	 */
	public List<CartItem> getItems() {
		return List.copyOf(items);
	}
}
