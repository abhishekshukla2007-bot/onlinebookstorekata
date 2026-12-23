package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.bookstore.auth.entity.User;
import com.bookstore.cart.entity.Cart;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.entity.Order;
import com.bookstore.order.exception.PaymentFailedException;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.service.PaymentService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class CheckoutRollbackIntegrationTest {

	private static final CheckoutRequest REQUEST = new CheckoutRequest(PaymentMethod.CARD);

	@Autowired
	private CheckoutService checkoutService;

	@MockitoBean
	private PaymentService paymentService;

	@MockitoBean
	private OrderRepository orderRepository;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private Long userId;
	private Long bookId;

	@BeforeEach
	void setUp() {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			String isbn = Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 10_000_000_000_000L));
			User user = new User("Rollback Reader", UUID.randomUUID() + "@example.com", "password-hash");
			Book book = new Book(isbn, "Checkout rollback", "Author", new BigDecimal("10.00"), 5);
			entityManager.persist(user);
			entityManager.persist(book);
			Cart cart = new Cart(user);
			cart.addItem(book, 3);
			entityManager.persist(cart);
			entityManager.flush();
			userId = user.getId();
			bookId = book.getId();
		});
	}

	@AfterEach
	void cleanUp() {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			if (userId != null) {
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
	void failedPaymentLeavesStockCartAndOrdersUnchanged() {
		when(paymentService.processPayment(PaymentMethod.CARD, new BigDecimal("30.00")))
				.thenReturn(new PaymentResult(false, null));

		assertThrows(PaymentFailedException.class, () -> checkoutService.checkout(userId, "payment-failure", REQUEST));

		assertPersistedStateUnchanged();
	}

	@Test
	void orderPersistenceFailureRollsBackAlreadyDeductedStock() {
		when(paymentService.processPayment(PaymentMethod.CARD, new BigDecimal("30.00")))
				.thenReturn(new PaymentResult(true, "payment-reference"));
		when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
			entityManager.flush();
			assertEquals(2, jdbcTemplate.queryForObject("SELECT available_stock FROM books WHERE id = ?",
					Integer.class, bookId));
			entityManager.persist(invocation.getArgument(0, Order.class));
			entityManager.flush();
			assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id = ?",
					Integer.class, userId));
			throw new DataIntegrityViolationException("Simulated order persistence failure");
		});

		assertThrows(DataIntegrityViolationException.class,
				() -> checkoutService.checkout(userId, "persistence-failure", REQUEST));

		verify(orderRepository).saveAndFlush(any(Order.class));
		assertPersistedStateUnchanged();
	}

	private void assertPersistedStateUnchanged() {
		assertEquals(5, jdbcTemplate.queryForObject("SELECT available_stock FROM books WHERE id = ?",
				Integer.class, bookId));
		assertEquals(3, jdbcTemplate.queryForObject("SELECT i.quantity FROM cart_items i "
				+ "JOIN carts c ON c.id = i.cart_id WHERE c.user_id = ? AND i.book_id = ?",
				Integer.class, userId, bookId));
		assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cart_items i "
				+ "JOIN carts c ON c.id = i.cart_id WHERE c.user_id = ?", Integer.class, userId));
		assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id = ?",
				Integer.class, userId));
		assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_items WHERE book_id = ?",
				Integer.class, bookId));
	}
}
