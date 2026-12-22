package com.bookstore.catalogue.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import com.bookstore.catalogue.dto.BookResponse;
import com.bookstore.catalogue.entity.Book;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class BookMapperTest {

	@Test
	void mapsEveryResponseField() {
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		ReflectionTestUtils.setField(book, "id", 42L);

		BookResponse response = BookMapper.toResponse(book);

		assertEquals(42L, response.id());
		assertEquals("9780134685991", response.isbn());
		assertEquals("Effective Java", response.title());
		assertEquals("Joshua Bloch", response.author());
		assertEquals(new BigDecimal("45.99"), response.price());
		assertEquals(7, response.availableStock());
	}

	@Test
	void rejectsNullBook() {
		assertThrows(NullPointerException.class, () -> BookMapper.toResponse(null));
	}
}
