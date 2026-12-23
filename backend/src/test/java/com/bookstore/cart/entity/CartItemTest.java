package com.bookstore.cart.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import com.bookstore.auth.entity.User;
import com.bookstore.catalogue.entity.Book;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CartItemTest {

	private Cart cart;
	private Book book;

	@BeforeEach
	void setUp() {
		cart = new Cart(new User("Cart Reader", "cart@example.com", "password-hash"));
		book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void rejectsNonPositiveInitialQuantity(int quantity) {
		assertThrows(IllegalArgumentException.class, () -> new CartItem(cart, book, quantity));
	}

	@Test
	void replacesQuantityWithPositiveValue() {
		CartItem item = new CartItem(cart, book, 2);

		item.updateQuantity(3);
		assertEquals(3, item.getQuantity());

		item.updateQuantity(1);
		assertEquals(1, item.getQuantity());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void rejectsNonPositiveUpdateWithoutChangingQuantity(int quantity) {
		CartItem item = new CartItem(cart, book, 2);

		assertThrows(IllegalArgumentException.class, () -> item.updateQuantity(quantity));

		assertEquals(2, item.getQuantity());
	}
}
