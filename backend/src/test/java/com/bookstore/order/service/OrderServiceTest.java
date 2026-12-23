package com.bookstore.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.bookstore.auth.entity.User;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.order.dto.OrderItemResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.payment.enums.PaymentMethod;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

	private static final long USER_ID = 42L;
	private static final long OTHER_USER_ID = 43L;
	private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

	@Mock
	private OrderRepository repository;

	@InjectMocks
	private OrderService service;

	@Test
	void retrievesOrderForUser() {
		Order order = order(10L, USER_ID);
		when(repository.findByIdAndUserId(10L, USER_ID)).thenReturn(Optional.of(order));

		OrderResponse result = service.getOrder(USER_ID, 10L);

		assertEquals(response(10L), result);
		verify(repository).findByIdAndUserId(10L, USER_ID);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void retrievesPaginatedOrderHistoryForUser() {
		Pageable pageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "createdAt"));
		when(repository.findByUserId(USER_ID, pageable))
				.thenReturn(new PageImpl<>(List.of(order(10L, USER_ID), order(11L, USER_ID)), pageable, 5));

		PageResponse<OrderResponse> result = service.getOrders(USER_ID, pageable);

		assertEquals(List.of(response(10L), response(11L)), result.content());
		assertEquals(1, result.pageNumber());
		assertEquals(2, result.pageSize());
		assertEquals(5, result.totalElements());
		assertEquals(3, result.totalPages());
		verify(repository).findByUserId(USER_ID, pageable);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void returnsEmptyHistoryWithPageMetadata() {
		Pageable pageable = PageRequest.of(0, 10);
		when(repository.findByUserId(USER_ID, pageable)).thenReturn(Page.empty(pageable));

		PageResponse<OrderResponse> result = service.getOrders(USER_ID, pageable);

		assertEquals(List.of(), result.content());
		assertEquals(0, result.pageNumber());
		assertEquals(10, result.pageSize());
		assertEquals(0, result.totalElements());
		assertEquals(0, result.totalPages());
		verify(repository).findByUserId(USER_ID, pageable);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void throwsWhenOrderDoesNotExist() {
		when(repository.findByIdAndUserId(99L, USER_ID)).thenReturn(Optional.empty());

		assertThrows(OrderNotFoundException.class, () -> service.getOrder(USER_ID, 99L));

		verify(repository).findByIdAndUserId(99L, USER_ID);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void doesNotReturnAnotherUsersOrder() {
		Order otherUsersOrder = order(10L, OTHER_USER_ID);
		when(repository.findByIdAndUserId(10L, OTHER_USER_ID)).thenReturn(Optional.of(otherUsersOrder));
		when(repository.findByIdAndUserId(10L, USER_ID)).thenReturn(Optional.empty());

		assertEquals(response(10L), service.getOrder(OTHER_USER_ID, 10L));
		assertThrows(OrderNotFoundException.class, () -> service.getOrder(USER_ID, 10L));

		verify(repository).findByIdAndUserId(10L, OTHER_USER_ID);
		verify(repository).findByIdAndUserId(10L, USER_ID);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void returnsOnlyRequestedUsersHistory() {
		Pageable pageable = PageRequest.of(0, 10);
		when(repository.findByUserId(USER_ID, pageable))
				.thenReturn(new PageImpl<>(List.of(order(10L, USER_ID)), pageable, 1));
		when(repository.findByUserId(OTHER_USER_ID, pageable))
				.thenReturn(new PageImpl<>(List.of(order(11L, OTHER_USER_ID)), pageable, 1));

		assertEquals(List.of(response(10L)), service.getOrders(USER_ID, pageable).content());
		assertEquals(List.of(response(11L)), service.getOrders(OTHER_USER_ID, pageable).content());

		verify(repository).findByUserId(USER_ID, pageable);
		verify(repository).findByUserId(OTHER_USER_ID, pageable);
		verifyNoMoreInteractions(repository);
	}

	private Order order(long orderId, long userId) {
		User user = new User("Reader", "reader@example.com", "password-hash");
		ReflectionTestUtils.setField(user, "id", userId);
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 10);
		ReflectionTestUtils.setField(book, "id", 1L);
		Order order = Order.builder()
				.user(user)
				.paymentMethod(PaymentMethod.CARD)
				.paymentReference("payment-reference")
				.idempotencyKey("order-key")
				.items(List.of(OrderItem.builder().book(book).quantity(2).build()))
				.build();
		ReflectionTestUtils.setField(order, "id", orderId);
		ReflectionTestUtils.setField(order, "createdAt", CREATED_AT);
		return order;
	}

	private OrderResponse response(long orderId) {
		return new OrderResponse(orderId, OrderStatus.CONFIRMED, PaymentMethod.CARD, "payment-reference",
				new BigDecimal("91.98"), CREATED_AT,
				List.of(new OrderItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2,
						new BigDecimal("91.98"))));
	}
}
