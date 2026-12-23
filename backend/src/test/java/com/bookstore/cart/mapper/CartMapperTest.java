package com.bookstore.cart.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.cart.dto.CartItemResponse;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.entity.Cart;
import com.bookstore.catalogue.entity.Book;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CartMapperTest {

	@Test
	void mapsCartIdItemsAndTotal() {
		Cart cart = new Cart(new User("Reader", "reader@example.com", "password-hash"));
		ReflectionTestUtils.setField(cart, "id", 10L);
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		ReflectionTestUtils.setField(book, "id", 1L);
		cart.addItem(book, 2);

		CartResponse response = CartMapper.toResponse(cart);

		assertEquals(10L, response.id());
		assertEquals(List.of(new CartItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2,
				new BigDecimal("91.98"))), response.items());
		assertEquals(new BigDecimal("91.98"), response.total());
	}

	@Test
	void mapsEmptyCartWithoutId() {
		CartResponse response = CartMapper.emptyCart();

		assertNull(response.id());
		assertEquals(List.of(), response.items());
		assertEquals(BigDecimal.ZERO, response.total());
	}
}
