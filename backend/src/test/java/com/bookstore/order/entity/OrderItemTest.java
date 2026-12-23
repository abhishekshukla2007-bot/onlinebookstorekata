package com.bookstore.order.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import com.bookstore.catalogue.entity.Book;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class OrderItemTest {

	@Test
	void builderCapturesBookAndQuantityWithPriceSnapshot() {
		Book book = book(new BigDecimal("45.99"));

		OrderItem item = OrderItem.builder().book(book).quantity(2).build();

		assertEquals(1L, item.getBookId());
		assertEquals("Effective Java", item.getBookTitle());
		assertEquals(2, item.getQuantity());
		assertEquals(new BigDecimal("45.99"), item.getUnitPrice());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1, Integer.MIN_VALUE})
	void builderRejectsNonPositiveQuantities(int quantity) {
		Book book = book(new BigDecimal("45.99"));

		assertThrows(IllegalArgumentException.class,
				() -> OrderItem.builder().book(book).quantity(quantity).build());
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"0", "0.00", "-0.01", "-10"})
	void builderRejectsMissingOrNonPositiveBookPrices(String price) {
		Book book = book(price == null ? null : new BigDecimal(price));

		assertThrows(IllegalArgumentException.class,
				() -> OrderItem.builder().book(book).quantity(1).build());
	}

	@Test
	void priceRemainsSnapshotAfterBookPriceChanges() {
		Book book = book(new BigDecimal("45.99"));
		OrderItem item = OrderItem.builder().book(book).quantity(2).build();

		ReflectionTestUtils.setField(book, "price", new BigDecimal("99.99"));
		ReflectionTestUtils.setField(book, "title", "Changed title");
		ReflectionTestUtils.setField(book, "id", 2L);

		assertEquals(1L, item.getBookId());
		assertEquals("Effective Java", item.getBookTitle());
		assertEquals(new BigDecimal("45.99"), item.getUnitPrice());
		assertEquals(new BigDecimal("91.98"), item.calculateSubtotal());
	}

	@Test
	void rejectsBookWithoutId() {
		Book book = book(new BigDecimal("45.99"));
		ReflectionTestUtils.setField(book, "id", null);

		assertThrows(IllegalArgumentException.class, () -> OrderItem.builder().book(book).quantity(1).build());
	}

	@Test
	void rejectsMissingBook() {
		assertThrows(IllegalArgumentException.class, () -> OrderItem.builder().quantity(1).build());
	}

	private Book book(BigDecimal price) {
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", price, 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		return book;
	}
}
