package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.payment.enums.PaymentMethod;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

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

	private Order order(User user, Book book, String key, String reference) {
		return Order.builder().user(user).paymentMethod(PaymentMethod.CARD)
				.paymentReference(reference).idempotencyKey(key)
				.items(List.of(OrderItem.builder().book(book).quantity(1).build())).build();
	}
}
