package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;

import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.service.InventoryService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class InventoryServiceTransactionTest {

	@Autowired
	private InventoryService service;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Test
	void bothMethodsRequireAnExistingTransaction() {
		assertTrue(AopUtils.isAopProxy(service));
		assertThrows(IllegalTransactionStateException.class, () -> service.lockAndValidateStock(Map.of()));
		assertThrows(IllegalTransactionStateException.class, () -> service.deductStock(Map.of(), Map.of()));
	}

	@Test
	void bothMethodsParticipateInTheExistingTransaction() {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 5);
			entityManager.persist(book);
			entityManager.flush();
			Long bookId = book.getId();
			entityManager.clear();

			Map<Long, Integer> quantities = Map.of(bookId, 2);
			Map<Long, Book> lockedBooks = service.lockAndValidateStock(quantities);
			Book lockedBook = lockedBooks.get(bookId);

			assertEquals(LockModeType.PESSIMISTIC_WRITE, entityManager.getLockMode(lockedBook));
			assertEquals(5, lockedBook.getAvailableStock());
			service.deductStock(lockedBooks, quantities);
			entityManager.flush();
			entityManager.clear();
			assertEquals(3, entityManager.find(Book.class, bookId).getAvailableStock());
			status.setRollbackOnly();
		});
	}
}
