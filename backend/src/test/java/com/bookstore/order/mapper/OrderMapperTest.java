package com.bookstore.order.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.order.dto.OrderItemResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.payment.enums.PaymentMethod;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

class OrderMapperTest {

	@Test
	void mapsOrderUsingStoredBookSnapshots() {
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		OrderItem item = OrderItem.builder().book(book).quantity(2).build();
		Order order = Order.builder()
				.user(new User("Reader", "reader@example.com", "password-hash"))
				.paymentMethod(PaymentMethod.CARD)
				.paymentReference("payment-reference")
				.idempotencyKey("order-key")
				.items(List.of(item))
				.build();
		Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
		ReflectionTestUtils.setField(order, "id", 10L);
		ReflectionTestUtils.setField(order, "createdAt", createdAt);
		ReflectionTestUtils.setField(book, "title", "Updated title");
		ReflectionTestUtils.setField(book, "price", new BigDecimal("100.00"));

		OrderResponse response = OrderMapper.toResponse(order);

		assertEquals(10L, response.id());
		assertEquals(OrderStatus.CONFIRMED, response.status());
		assertEquals(PaymentMethod.CARD, response.paymentMethod());
		assertEquals("payment-reference", response.paymentReference());
		assertEquals(new BigDecimal("91.98"), response.totalAmount());
		assertEquals(createdAt, response.createdAt());
		assertEquals(List.of(new OrderItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2,
				new BigDecimal("91.98"))), response.items());
		assertThrows(UnsupportedOperationException.class, () -> response.items().clear());
	}

	@Test
	void responseCopiesItems() {
		var items = new ArrayList<>(List.of(new OrderItemResponse(1L, "Book", BigDecimal.TEN, 1, BigDecimal.TEN)));
		OrderResponse response = new OrderResponse(1L, OrderStatus.CONFIRMED, PaymentMethod.CARD,
				"payment-reference", BigDecimal.TEN, Instant.EPOCH, items);

		items.clear();

		assertEquals(1, response.items().size());
		assertThrows(UnsupportedOperationException.class, () -> response.items().clear());
	}

	@Test
	void mapsPagesUsingExistingPageResponse() {
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", BigDecimal.TEN, 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		Order order = Order.builder()
				.user(new User("Reader", "reader@example.com", "password-hash"))
				.paymentMethod(PaymentMethod.CARD)
				.paymentReference("payment-reference")
				.idempotencyKey("order-key")
				.items(List.of(OrderItem.builder().book(book).quantity(1).build()))
				.build();
		Page<Order> page = new PageImpl<>(List.of(order), PageRequest.of(1, 2), 5);

		PageResponse<OrderResponse> response = PageResponse.from(page.map(OrderMapper::toResponse));

		assertEquals(List.of(OrderMapper.toResponse(order)), response.content());
		assertEquals(1, response.pageNumber());
		assertEquals(2, response.pageSize());
		assertEquals(5, response.totalElements());
		assertEquals(3, response.totalPages());
	}

	@Test
	void rejectsNullOrder() {
		assertThrows(NullPointerException.class, () -> OrderMapper.toResponse(null));
	}
}
