package com.bookstore.catalogue.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import com.bookstore.catalogue.exception.InsufficientStockException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookTest {

	private Book book;

	@BeforeEach
	void setUp() {
		book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
	}

	@Test
	void deductsStock() {
		book.deductStock(3);

		assertEquals(4, book.getAvailableStock());
	}

	@Test
	void allowsDeductingAllAvailableStock() {
		book.deductStock(7);

		assertEquals(0, book.getAvailableStock());
	}

	@Test
	void rejectsInsufficientStockWithoutChangingIt() {
		assertThrows(InsufficientStockException.class, () -> book.deductStock(8));

		assertEquals(7, book.getAvailableStock());
	}

	@Test
	void rejectsZeroQuantityWithoutChangingStock() {
		assertThrows(IllegalArgumentException.class, () -> book.deductStock(0));

		assertEquals(7, book.getAvailableStock());
	}

	@Test
	void rejectsNegativeQuantityWithoutChangingStock() {
		assertThrows(IllegalArgumentException.class, () -> book.deductStock(-1));

		assertEquals(7, book.getAvailableStock());
	}

	@Test
	void rejectsDeductionFromEmptyStock() {
		Book empty = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 0);

		assertThrows(InsufficientStockException.class, () -> empty.deductStock(1));
		assertEquals(0, empty.getAvailableStock());
	}
}
