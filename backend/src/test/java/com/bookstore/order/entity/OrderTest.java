package com.bookstore.order.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.payment.enums.PaymentMethod;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class OrderTest {

	@Test
	void builderConstructsOrderAndCalculatesTotalFromItemSnapshots() {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book firstBook = new Book("9780134685991", "Effective Java", "Joshua Bloch",
				new BigDecimal("45.99"), 10);
		Book secondBook = new Book("9780132350884", "Clean Code", "Robert C. Martin",
				new BigDecimal("35.99"), 10);
		ReflectionTestUtils.setField(firstBook, "id", 1L);
		ReflectionTestUtils.setField(secondBook, "id", 2L);
		OrderItem first = OrderItem.builder().book(firstBook).quantity(2).build();
		OrderItem second = OrderItem.builder().book(secondBook).quantity(3).build();

		Order order = orderBuilder().user(user).paymentMethod(PaymentMethod.CARD).items(List.of(first, second)).build();

		assertSame(user, order.getUser());
		assertEquals(List.of(first, second), order.getItems());
		assertEquals(PaymentMethod.CARD, order.getPaymentMethod());
		assertEquals(OrderStatus.CONFIRMED, order.getStatus());
		assertEquals("payment-reference", order.getPaymentReference());
		assertEquals("order-key", order.getIdempotencyKey());
		assertEquals(new BigDecimal("199.95"), order.getTotalAmount());

		ReflectionTestUtils.setField(firstBook, "price", new BigDecimal("100.00"));
		ReflectionTestUtils.setField(secondBook, "price", new BigDecimal("200.00"));
		assertEquals(new BigDecimal("199.95"), order.getTotalAmount());
	}

	@Test
	void rejectsEmptyOrder() {
		User user = new User("Order Reader", "order@example.com", "password-hash");

		assertThrows(IllegalArgumentException.class,
				() -> orderBuilder().user(user).paymentMethod(PaymentMethod.CARD).items(List.of()).build());
	}

	@Test
	void rejectsMissingUserOrPaymentMethod() {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		OrderItem item = OrderItem.builder().book(book).quantity(1).build();

		assertThrows(IllegalArgumentException.class,
				() -> orderBuilder().paymentMethod(PaymentMethod.CARD).items(List.of(item)).build());
		assertThrows(IllegalArgumentException.class, () -> orderBuilder().user(user).items(List.of(item)).build());
	}

	@Test
	void protectsItemsFromExternalModification() {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		OrderItem item = OrderItem.builder().book(book).quantity(1).build();
		var items = new ArrayList<>(List.of(item));
		Order order = orderBuilder().user(user).paymentMethod(PaymentMethod.UPI).items(items).build();

		items.clear();
		assertEquals(List.of(item), order.getItems());
		assertThrows(UnsupportedOperationException.class, () -> order.getItems().clear());
		assertThrows(UnsupportedOperationException.class, () -> order.getItems().remove(item));
		assertEquals(OrderStatus.CONFIRMED, order.getStatus());
		assertEquals(new BigDecimal("45.99"), order.getTotalAmount());
		assertSame(order, item.getOrder());
	}

	@Test
	void rejectsMissingOrPreviouslyAttachedItems() {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		OrderItem item = OrderItem.builder().book(book).quantity(1).build();
		orderBuilder().user(user).paymentMethod(PaymentMethod.CARD).items(List.of(item)).build();
		OrderItem unattached = OrderItem.builder().book(book).quantity(2).build();

		assertThrows(IllegalArgumentException.class,
				() -> orderBuilder().user(user).paymentMethod(PaymentMethod.CARD).build());
		assertThrows(IllegalArgumentException.class,
				() -> orderBuilder().user(user).paymentMethod(PaymentMethod.CARD)
						.items(List.of(unattached, item)).build());
		assertNull(unattached.getOrder());
		assertThrows(IllegalArgumentException.class,
				() -> orderBuilder().user(user).paymentMethod(PaymentMethod.CARD)
						.items(List.of(unattached, unattached)).build());
	}

	@Test
	void builderMaintainsBothSidesAndSnapshotsTotal() {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		Book secondBook = new Book("9780132350884", "Clean Code", "Robert C. Martin",
				new BigDecimal("35.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		ReflectionTestUtils.setField(secondBook, "id", 2L);
		OrderItem first = OrderItem.builder().book(book).quantity(2).build();
		OrderItem second = OrderItem.builder().book(secondBook).quantity(3).build();
		Order order = orderBuilder().user(user).paymentMethod(PaymentMethod.CARD)
				.items(List.of(first, second)).build();
		ReflectionTestUtils.setField(secondBook, "price", new BigDecimal("100.00"));

		assertEquals(List.of(first, second), order.getItems());
		assertSame(order, first.getOrder());
		assertSame(order, second.getOrder());
		assertEquals(new BigDecimal("199.95"), order.getTotalAmount());
		assertThrows(UnsupportedOperationException.class, () -> order.getItems().add(second));
	}

	@Test
	void rejectsMissingOrInvalidPaymentDetails() {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		OrderItem item = OrderItem.builder().book(book).quantity(1).build();

		for (String invalid : new String[] {null, "", " ", "x".repeat(101)}) {
			assertThrows(IllegalArgumentException.class, () -> orderBuilder().user(user)
					.paymentMethod(PaymentMethod.CARD).paymentReference(invalid).items(List.of(item)).build());
			assertThrows(IllegalArgumentException.class, () -> orderBuilder().user(user)
					.paymentMethod(PaymentMethod.CARD).idempotencyKey(invalid).items(List.of(item)).build());
		}
		assertNull(item.getOrder());
	}

	@ParameterizedTest
	@EnumSource(PaymentMethod.class)
	void acceptsMaximumLengthPaymentDetailsForEachMethod(PaymentMethod method) {
		User user = new User("Order Reader", "order@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("0.01"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		OrderItem item = OrderItem.builder().book(book).quantity(3).build();
		String paymentReference = "p".repeat(100);
		String idempotencyKey = "k".repeat(100);

		Order order = Order.builder().user(user).paymentMethod(method).paymentReference(paymentReference)
				.idempotencyKey(idempotencyKey).items(List.of(item)).build();

		assertEquals(method, order.getPaymentMethod());
		assertEquals(paymentReference, order.getPaymentReference());
		assertEquals(idempotencyKey, order.getIdempotencyKey());
		assertEquals(OrderStatus.CONFIRMED, order.getStatus());
		assertEquals(new BigDecimal("0.03"), order.getTotalAmount());
	}

	private Order.OrderBuilder orderBuilder() {
		return Order.builder().paymentReference("payment-reference").idempotencyKey("order-key");
	}
}
