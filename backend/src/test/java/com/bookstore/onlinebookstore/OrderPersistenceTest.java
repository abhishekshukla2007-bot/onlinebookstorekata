package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import com.bookstore.auth.entity.User;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.order.dto.OrderItemResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.order.service.OrderService;
import com.bookstore.payment.enums.PaymentMethod;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrderPersistenceTest {

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private OrderRepository repository;

	@Autowired
	private OrderService orderService;

	@Test
	void idempotencyKeyLimitMatchesDatabaseColumn() {
		Number columnLength = (Number) entityManager.createNativeQuery(
				"SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS "
						+ "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'ORDERS' AND COLUMN_NAME = 'IDEMPOTENCY_KEY'")
				.getSingleResult();

		assertEquals(Order.MAX_IDEMPOTENCY_KEY_LENGTH, columnLength.intValue());
		assertEquals(100, columnLength.intValue());
	}

	@Test
	void persistsConfirmedOrderAndSnapshotsWithoutDependingOnBook() {
		User user = new User("Order Reader", "order-persistence@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		entityManager.persist(user);
		entityManager.persist(book);
		Long bookId = book.getId();
		OrderItem item = OrderItem.builder().book(book).quantity(2).build();
		Order order = Order.builder().user(user).paymentMethod(PaymentMethod.UPI)
				.paymentReference("UPI-reference").idempotencyKey("order-key").items(List.of(item)).build();
		entityManager.persist(order);
		entityManager.flush();
		Long orderId = order.getId();
		entityManager.remove(book);
		entityManager.flush();
		entityManager.clear();

		Order stored = entityManager.find(Order.class, orderId);
		assertEquals(OrderStatus.CONFIRMED, stored.getStatus());
		assertEquals(PaymentMethod.UPI, stored.getPaymentMethod());
		assertEquals(user.getId(), stored.getUser().getId());
		assertEquals(1, stored.getItems().size());
		assertEquals(bookId, stored.getItems().getFirst().getBookId());
		assertEquals("Effective Java", stored.getItems().getFirst().getBookTitle());
		assertEquals(new BigDecimal("45.99"), stored.getItems().getFirst().getUnitPrice());
		assertEquals(2, stored.getItems().getFirst().getQuantity());
		assertEquals(new BigDecimal("91.98"), stored.getTotalAmount());
		assertEquals("UPI-reference", stored.getPaymentReference());
		assertEquals("order-key", stored.getIdempotencyKey());
		assertNotNull(stored.getCreatedAt());
	}

	@Test
	void persistsTotalForMultipleItems() {
		User user = new User("Additional Reader", "additional-order@example.com", "password-hash");
		Book firstBook = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		Book secondBook = new Book("9780132350884", "Clean Code", "Robert C. Martin",
				new BigDecimal("35.99"), 10);
		entityManager.persist(user);
		entityManager.persist(firstBook);
		entityManager.persist(secondBook);
		OrderItem first = OrderItem.builder().book(firstBook).quantity(1).build();
		OrderItem second = OrderItem.builder().book(secondBook).quantity(2).build();
		Order order = Order.builder().user(user).paymentMethod(PaymentMethod.CARD)
				.paymentReference("CARD-reference").idempotencyKey("multi-item-key")
				.items(List.of(first, second)).build();
		entityManager.persist(order);
		entityManager.flush();
		Long orderId = order.getId();
		entityManager.clear();

		Order stored = entityManager.find(Order.class, orderId);
		assertEquals(2, stored.getItems().size());
		assertEquals(new BigDecimal("117.97"), stored.getTotalAmount());
		for (OrderItem item : stored.getItems()) {
			assertEquals(orderId, item.getOrder().getId());
		}
	}

	@Test
	void rejectsDuplicateIdempotencyKeyForSameUser() {
		User user = new User("Unique Reader", "unique-order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		entityManager.persist(user);
		entityManager.persist(book);
		Order first = Order.builder().user(user).paymentMethod(PaymentMethod.CARD)
				.paymentReference("CARD-first").idempotencyKey("same-key")
				.items(List.of(OrderItem.builder().book(book).quantity(1).build())).build();
		Order duplicate = Order.builder().user(user).paymentMethod(PaymentMethod.UPI)
				.paymentReference("UPI-second").idempotencyKey("same-key")
				.items(List.of(OrderItem.builder().book(book).quantity(1).build())).build();
		entityManager.persist(first);
		entityManager.flush();

		assertThrows(PersistenceException.class, () -> {
			entityManager.persist(duplicate);
			entityManager.flush();
		});
	}

	@Test
	void repositoryScopesLookupsAndPaginationToUser() {
		User firstUser = new User("First Reader", "first-order@example.com", "password-hash");
		User secondUser = new User("Second Reader", "second-order@example.com", "password-hash");
		User noOrders = new User("Third Reader", "no-order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		entityManager.persist(firstUser);
		entityManager.persist(secondUser);
		entityManager.persist(noOrders);
		entityManager.persist(book);

		Order first = repository.saveAndFlush(order(firstUser, book, "shared-key", "CARD-first"));
		Order second = repository.saveAndFlush(order(firstUser, book, "other-key", "CARD-second"));
		Order otherUsersOrder = repository.saveAndFlush(order(secondUser, book, "shared-key", "CARD-third"));
		Long firstId = first.getId();
		Long secondId = second.getId();
		Long otherId = otherUsersOrder.getId();
		entityManager.clear();

		assertEquals(firstId, repository.findByUserIdAndIdempotencyKey(firstUser.getId(), "shared-key")
				.orElseThrow().getId());
		assertEquals(otherId, repository.findByUserIdAndIdempotencyKey(secondUser.getId(), "shared-key")
				.orElseThrow().getId());
		assertTrue(repository.findByUserIdAndIdempotencyKey(firstUser.getId(), "missing-key").isEmpty());
		assertTrue(repository.findByUserIdAndIdempotencyKey(noOrders.getId(), "shared-key").isEmpty());

		assertEquals(firstId, repository.findByIdAndUserId(firstId, firstUser.getId()).orElseThrow().getId());
		assertTrue(repository.findByIdAndUserId(firstId, secondUser.getId()).isEmpty());
		assertTrue(repository.findByIdAndUserId(-1L, firstUser.getId()).isEmpty());

		var firstPage = repository.findByUserId(firstUser.getId(), PageRequest.of(0, 1, Sort.by("id")));
		var secondPage = repository.findByUserId(firstUser.getId(), PageRequest.of(1, 1, Sort.by("id")));
		assertEquals(List.of(firstId), firstPage.getContent().stream().map(Order::getId).toList());
		assertEquals(2, firstPage.getTotalElements());
		assertEquals(2, firstPage.getTotalPages());
		assertEquals(List.of(secondId), secondPage.getContent().stream().map(Order::getId).toList());
		assertEquals(List.of(otherId), repository.findByUserId(secondUser.getId(), PageRequest.of(0, 10))
				.getContent().stream().map(Order::getId).toList());
		assertTrue(repository.findByUserId(noOrders.getId(), PageRequest.of(0, 10)).isEmpty());
	}

	@Test
	void orderHistoryFetchesItemsInBatchesAcrossMultipleOrders() {
		User user = new User("History Reader", "history-query@example.com", "password-hash");
		User otherUser = new User("Other Reader", "other-history-query@example.com", "password-hash");
		Book firstBook = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		Book secondBook = new Book("9780132350884", "Clean Code", "Robert C. Martin", new BigDecimal("35.99"), 10);
		entityManager.persist(user);
		entityManager.persist(otherUser);
		entityManager.persist(firstBook);
		entityManager.persist(secondBook);

		List<Long> orderIds = new ArrayList<>();
		for (int i = 0; i < 35; i++) {
			Order order = Order.builder().user(user).paymentMethod(PaymentMethod.CARD)
					.paymentReference("CARD-" + i).idempotencyKey("history-" + i)
					.items(List.of(OrderItem.builder().book(firstBook).quantity(1).build(),
							OrderItem.builder().book(secondBook).quantity(2).build()))
					.build();
			entityManager.persist(order);
			orderIds.add(order.getId());
		}
		entityManager.persist(order(otherUser, firstBook, "other-history", "CARD-other"));
		entityManager.flush();
		Long userId = user.getId();
		Long firstBookId = firstBook.getId();
		Long secondBookId = secondBook.getId();
		entityManager.clear();

		SessionFactory sessionFactory = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class);
		assertEquals("32", String.valueOf(entityManager.getEntityManagerFactory().getProperties()
				.get("hibernate.default_batch_fetch_size")));
		Statistics statistics = sessionFactory.getStatistics();
		boolean wasEnabled = statistics.isStatisticsEnabled();
		statistics.setStatisticsEnabled(true);
		try {
			long before = statistics.getPrepareStatementCount();
			var result = orderService.getOrders(userId, PageRequest.of(0, 33, Sort.by(Sort.Direction.DESC, "id")));
			long queryCount = statistics.getPrepareStatementCount() - before;

			Collections.reverse(orderIds);
			assertEquals(orderIds.subList(0, 33), result.content().stream().map(OrderResponse::id).toList());
			assertEquals(35, result.totalElements());
			assertEquals(2, result.totalPages());
			assertEquals(0, result.pageNumber());
			assertEquals(33, result.pageSize());
			result.content().forEach(order -> {
				assertEquals(2, order.items().size());
				assertEquals(Set.of(
						new OrderItemResponse(firstBookId, "Effective Java", new BigDecimal("45.99"), 1,
								new BigDecimal("45.99")),
						new OrderItemResponse(secondBookId, "Clean Code", new BigDecimal("35.99"), 2,
								new BigDecimal("71.98"))), Set.copyOf(order.items()));
			});
			assertTrue(queryCount <= 4, "Expected at most 4 statements (page, count and two item batches), got "
					+ queryCount);
		}
		finally {
			statistics.setStatisticsEnabled(wasEnabled);
		}
	}

	private Order order(User user, Book book, String key, String reference) {
		return Order.builder().user(user).paymentMethod(PaymentMethod.CARD)
				.paymentReference(reference).idempotencyKey(key)
				.items(List.of(OrderItem.builder().book(book).quantity(1).build())).build();
	}
}
