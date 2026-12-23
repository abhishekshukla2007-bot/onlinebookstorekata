package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;

import com.bookstore.catalogue.entity.Book;
import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BookPersistenceTests {

	@Autowired
	private EntityManager entityManager;

	@Test
	void persistsBookAndUpdatesAuditTimestamp() {
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		entityManager.persist(book);
		entityManager.flush();
		Long id = book.getId();
		assertNotNull(id);
		assertNotNull(book.getCreatedAt());
		assertNotNull(book.getUpdatedAt());

		entityManager.clear();
		book = entityManager.find(Book.class, id);
		assertEquals("9780134685991", book.getIsbn());
		assertEquals("Effective Java", book.getTitle());
		assertEquals("Joshua Bloch", book.getAuthor());
		assertEquals(0, new BigDecimal("45.99").compareTo(book.getPrice()));
		assertEquals(7, book.getAvailableStock());
		Instant createdAt = book.getCreatedAt();

		Instant oldUpdate = Instant.parse("2000-01-01T00:00:00Z");
		entityManager.createNativeQuery("UPDATE books SET updated_at = :updatedAt WHERE id = :id")
				.setParameter("updatedAt", oldUpdate)
				.setParameter("id", id)
				.executeUpdate();
		entityManager.clear();
		book = entityManager.find(Book.class, id);
		ReflectionTestUtils.setField(book, "title", "Effective Java, Third Edition");
		entityManager.flush();
		entityManager.clear();

		book = entityManager.find(Book.class, id);
		assertEquals("Effective Java, Third Edition", book.getTitle());
		assertEquals(createdAt, book.getCreatedAt());
		assertNotNull(book.getUpdatedAt());
		assertTrue(book.getUpdatedAt().isAfter(oldUpdate));
		assertFalse(book.getUpdatedAt().isBefore(book.getCreatedAt()));
	}
}
