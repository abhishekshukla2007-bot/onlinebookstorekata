package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;

import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.InsufficientStockException;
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
import org.springframework.transaction.TransactionDefinition;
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

	@Test
	void lockingRefreshesPreviouslyManagedBookBeforeStockValidation() {
		var transaction = new TransactionTemplate(transactionManager);
		var separateTransaction = new TransactionTemplate(transactionManager);
		separateTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		Long bookId = transaction.execute(status -> {
			Book book = new Book("9780134685991", "Original title", "Joshua Bloch", new BigDecimal("45.99"), 5);
			entityManager.persist(book);
			entityManager.flush();
			return book.getId();
		});

		try {
			transaction.executeWithoutResult(status -> {
				Book managedBook = entityManager.find(Book.class, bookId);
				assertEquals(5, managedBook.getAvailableStock());

				separateTransaction.executeWithoutResult(otherStatus -> {
					entityManager.createQuery("update Book b set b.availableStock = :stock, b.title = :title, "
							+ "b.price = :price where b.id = :id")
							.setParameter("stock", 1)
							.setParameter("title", "Updated title")
							.setParameter("price", new BigDecimal("55.00"))
							.setParameter("id", bookId)
							.executeUpdate();
				});

				Book lockedBook = service.lockAndValidateStock(Map.of(bookId, 1)).get(bookId);

				assertSame(managedBook, lockedBook);
				assertEquals(LockModeType.PESSIMISTIC_WRITE, entityManager.getLockMode(lockedBook));
				assertEquals(1, lockedBook.getAvailableStock());
				assertEquals("Updated title", lockedBook.getTitle());
				assertEquals(new BigDecimal("55.00"), lockedBook.getPrice());
				assertThrows(InsufficientStockException.class,
						() -> service.lockAndValidateStock(Map.of(bookId, 2)));
				status.setRollbackOnly();
			});
		}
		finally {
			transaction.executeWithoutResult(status ->
					entityManager.createQuery("delete from Book b where b.id = :id")
							.setParameter("id", bookId).executeUpdate());
		}
	}
}
