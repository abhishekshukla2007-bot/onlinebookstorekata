package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.bookstore.auth.entity.User;
import com.bookstore.cart.entity.Cart;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.payment.enums.PaymentMethod;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class CheckoutConcurrencyIntegrationTest {

	private static final CheckoutRequest REQUEST = new CheckoutRequest(PaymentMethod.CARD);

	@Autowired
	private CheckoutService checkoutService;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final List<Long> userIds = new ArrayList<>();
	private Long bookId;

	@BeforeEach
	void setUp() {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			String isbn = Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 10_000_000_000_000L));
			Book book = new Book(isbn, "Concurrent checkout", "Author", new BigDecimal("10.00"), 5);
			entityManager.persist(book);
			entityManager.flush();
			bookId = book.getId();
		});
	}

	@AfterEach
	void cleanUp() {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			for (Long userId : userIds) {
				jdbcTemplate.update("DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE user_id = ?)", userId);
				jdbcTemplate.update("DELETE FROM orders WHERE user_id = ?", userId);
				jdbcTemplate.update("DELETE FROM cart_items WHERE cart_id IN (SELECT id FROM carts WHERE user_id = ?)", userId);
				jdbcTemplate.update("DELETE FROM carts WHERE user_id = ?", userId);
				jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
			}
			if (bookId != null) {
				jdbcTemplate.update("DELETE FROM books WHERE id = ?", bookId);
			}
		});
	}

	@Test
	void differentUsersCannotOversellSharedStock() throws Exception {
		long firstUser = createUserWithCart(3);
		long secondUser = createUserWithCart(3);
		var started = new CountDownLatch(2);

		try (var executor = Executors.newFixedThreadPool(2)) {
			List<Future<OrderResponse>> futures = new ArrayList<>();
			new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
				entityManager.find(Book.class, bookId, LockModeType.PESSIMISTIC_WRITE);
				futures.add(executor.submit(() -> {
					started.countDown();
					return checkoutService.checkout(firstUser, "first-key", REQUEST);
				}));
				futures.add(executor.submit(() -> {
					started.countDown();
					return checkoutService.checkout(secondUser, "second-key", REQUEST);
				}));
				await(started);
				assertBlocked(futures);
			});

			int successes = 0;
			int insufficientStock = 0;
			for (Future<OrderResponse> future : futures) {
				try {
					OrderResponse response = future.get(30, TimeUnit.SECONDS);
					assertNotNull(response.id());
					assertEquals(3, response.items().getFirst().quantity());
					successes++;
				}
				catch (ExecutionException exception) {
					assertInstanceOf(InsufficientStockException.class, exception.getCause());
					insufficientStock++;
				}
			}
			assertEquals(1, successes);
			assertEquals(1, insufficientStock);
		}

		assertEquals(2, stock());
		assertEquals(1, orderCount(firstUser) + orderCount(secondUser));
		assertEquals(3, orderedQuantity());
		assertEquals(1, cartItemCount(firstUser) + cartItemCount(secondUser));
	}

	@Test
	void sameUserAndKeyProduceOneOrderAndOneDeduction() throws Exception {
		long userId = createUserWithCart(3);
		var started = new CountDownLatch(2);

		try (var executor = Executors.newFixedThreadPool(2)) {
			List<Future<OrderResponse>> futures = new ArrayList<>();
			new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
				entityManager.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
				futures.add(executor.submit(() -> {
					started.countDown();
					return checkoutService.checkout(userId, "same-key", REQUEST);
				}));
				futures.add(executor.submit(() -> {
					started.countDown();
					return checkoutService.checkout(userId, "same-key", REQUEST);
				}));
				await(started);
				assertBlocked(futures);
			});

			OrderResponse first = futures.get(0).get(30, TimeUnit.SECONDS);
			OrderResponse second = futures.get(1).get(30, TimeUnit.SECONDS);
			assertNotNull(first.id());
			assertEquals(first, second);
			assertEquals(3, first.items().getFirst().quantity());
		}

		assertEquals(2, stock());
		assertEquals(1, orderCount(userId));
		assertEquals(3, orderedQuantity());
		assertEquals(0, cartItemCount(userId));
	}

	private long createUserWithCart(int quantity) {
		Long userId = new TransactionTemplate(transactionManager).execute(status -> {
			User user = new User("Checkout Reader", UUID.randomUUID() + "@example.com", "password-hash");
			entityManager.persist(user);
			Cart cart = new Cart(user);
			cart.addItem(entityManager.find(Book.class, bookId), quantity);
			entityManager.persist(cart);
			entityManager.flush();
			return user.getId();
		});
		userIds.add(userId);
		return userId;
	}

	private void await(CountDownLatch latch) {
		try {
			assertTrue(latch.await(10, TimeUnit.SECONDS), "Both checkout tasks must start");
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(exception);
		}
	}

	private void assertBlocked(List<Future<OrderResponse>> futures) {
		for (Future<OrderResponse> future : futures) {
			assertThrows(TimeoutException.class, () -> future.get(300, TimeUnit.MILLISECONDS));
		}
	}

	private int stock() {
		return jdbcTemplate.queryForObject("SELECT available_stock FROM books WHERE id = ?", Integer.class, bookId);
	}

	private int orderCount(long userId) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id = ?", Integer.class, userId);
	}

	private int orderedQuantity() {
		return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE book_id = ?",
				Integer.class, bookId);
	}

	private int cartItemCount(long userId) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cart_items i JOIN carts c ON c.id = i.cart_id "
				+ "WHERE c.user_id = ? AND i.book_id = ?", Integer.class, userId, bookId);
	}
}
