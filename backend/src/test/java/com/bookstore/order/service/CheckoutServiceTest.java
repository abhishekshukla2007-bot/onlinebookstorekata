package com.bookstore.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.repository.CartRepository;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.catalogue.service.InventoryService;
import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.OrderItemResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.IdempotencyConflictException;
import com.bookstore.order.exception.PaymentFailedException;
import com.bookstore.order.mapper.OrderMapper;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.service.PaymentService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@ExtendWith(OutputCaptureExtension.class)
class CheckoutServiceTest {

	private static final long USER_ID = 42L;
	private static final String KEY = "checkout-key";
	private static final CheckoutRequest REQUEST = new CheckoutRequest(PaymentMethod.CARD);

	@Mock
	private UserRepository userRepository;

	@Mock
	private CartRepository cartRepository;

	@Mock
	private OrderRepository orderRepository;

	@Mock
	private InventoryService inventoryService;

	@Mock
	private PaymentService paymentService;

	@InjectMocks
	private CheckoutService service;

	private User user;
	private Book book;
	private Cart cart;

	@BeforeEach
	void setUp() {
		user = new User("Reader", "reader@example.com", "password-hash");
		ReflectionTestUtils.setField(user, "id", USER_ID);
		book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		ReflectionTestUtils.setField(book, "id", 1L);
		cart = new Cart(user);
		lenient().when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
	}

	@Test
	void successfulCheckoutPaysForLockedSnapshotsCreatesOrderDeductsStockAndClearsCart() {
		cart.addItem(book, 2);
		Book lockedBook = new Book("9780134685991", "Updated title", "Joshua Bloch", new BigDecimal("50.00"), 7);
		ReflectionTestUtils.setField(lockedBook, "id", 1L);
		Map<Long, Integer> quantities = Map.of(1L, 2);
		Map<Long, Book> lockedBooks = Map.of(1L, lockedBook);
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.empty());
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
		when(inventoryService.lockAndValidateStock(quantities)).thenReturn(lockedBooks);
		when(paymentService.processPayment(PaymentMethod.CARD, new BigDecimal("100.00")))
				.thenReturn(new PaymentResult(true, "payment-reference"));
		when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
			Order order = invocation.getArgument(0);
			ReflectionTestUtils.setField(order, "id", 10L);
			return order;
		});

		OrderResponse result = service.checkout(USER_ID, KEY, REQUEST);

		ArgumentCaptor<Order> saved = ArgumentCaptor.forClass(Order.class);
		verify(orderRepository).saveAndFlush(saved.capture());
		assertSame(user, saved.getValue().getUser());
		assertEquals(KEY, saved.getValue().getIdempotencyKey());
		assertEquals(OrderStatus.CONFIRMED, result.status());
		assertEquals(10L, result.id());
		assertEquals(PaymentMethod.CARD, result.paymentMethod());
		assertEquals("payment-reference", result.paymentReference());
		assertEquals(new BigDecimal("100.00"), result.totalAmount());
		assertEquals(List.of(new OrderItemResponse(1L, "Updated title", new BigDecimal("50.00"), 2,
				new BigDecimal("100.00"))), result.items());
		assertTrue(cart.isEmpty());
		InOrder sequence = inOrder(inventoryService, paymentService);
		sequence.verify(inventoryService).lockAndValidateStock(quantities);
		sequence.verify(paymentService).processPayment(PaymentMethod.CARD, new BigDecimal("100.00"));
		sequence.verify(inventoryService).deductStock(lockedBooks, quantities);
	}

	@Test
	void replayReturnsExistingOrderWithoutRepeatingCheckout(CapturedOutput output) {
		Order existing = existingOrder();
		cart.addItem(book, 1);
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.of(existing));

		OrderResponse result = service.checkout(USER_ID, KEY, REQUEST);

		assertEquals(OrderMapper.toResponse(existing), result);
		assertTrue(output.getOut().contains("Checkout replay: orderId=10, userId=42"));
		assertFalse(output.getOut().contains(KEY));
		assertFalse(cart.isEmpty());
		verifyNoInteractions(cartRepository, inventoryService, paymentService);
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@Test
	void replayWithDifferentPaymentMethodRejectsConflictWithoutSideEffects(CapturedOutput output) {
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.of(existingOrder()));

		assertThrows(IdempotencyConflictException.class,
				() -> service.checkout(USER_ID, KEY, new CheckoutRequest(PaymentMethod.UPI)));

		assertTrue(output.getOut().contains("Checkout rejected: idempotency conflict for userId=42"));
		assertFalse(output.getOut().contains(KEY));
		verifyNoInteractions(cartRepository, inventoryService, paymentService);
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@Test
	void rejectsMissingCart() {
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.empty());
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

		assertThrows(EmptyCartException.class, () -> service.checkout(USER_ID, KEY, REQUEST));

		verifyNoInteractions(inventoryService, paymentService);
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@Test
	void rejectsEmptyCart() {
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.empty());
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));

		assertThrows(EmptyCartException.class, () -> service.checkout(USER_ID, KEY, REQUEST));

		verifyNoInteractions(inventoryService, paymentService);
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@Test
	void rejectsInsufficientStockBeforePaymentWithoutChangingCart() {
		cart.addItem(book, 2);
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.empty());
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
		when(inventoryService.lockAndValidateStock(Map.of(1L, 2))).thenThrow(new InsufficientStockException(1L));

		assertThrows(InsufficientStockException.class, () -> service.checkout(USER_ID, KEY, REQUEST));

		assertEquals(2, cart.getItems().getFirst().getQuantity());
		assertEquals(7, book.getAvailableStock());
		verify(inventoryService, never()).deductStock(any(), any());
		verifyNoInteractions(paymentService);
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@Test
	void rejectsFailedPaymentWithoutDeductingStockOrClearingCart(CapturedOutput output) {
		cart.addItem(book, 2);
		when(orderRepository.findByUserIdAndIdempotencyKey(USER_ID, KEY)).thenReturn(Optional.empty());
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
		when(inventoryService.lockAndValidateStock(Map.of(1L, 2))).thenReturn(Map.of(1L, book));
		when(paymentService.processPayment(PaymentMethod.CARD, new BigDecimal("91.98")))
				.thenReturn(new PaymentResult(false, null));

		assertThrows(PaymentFailedException.class, () -> service.checkout(USER_ID, KEY, REQUEST));

		assertTrue(output.getOut().contains("Checkout payment failed: userId=42, paymentMethod=CARD"));
		assertFalse(output.getOut().contains(KEY));
		assertEquals(2, cart.getItems().getFirst().getQuantity());
		assertEquals(7, book.getAvailableStock());
		verify(inventoryService, never()).deductStock(any(), any());
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@ParameterizedTest
	@MethodSource("invalidKeys")
	void rejectsInvalidIdempotencyKeysBeforeCheckout(String key) {
		assertThrows(InvalidRequestException.class, () -> service.checkout(USER_ID, key, REQUEST));

		verifyNoInteractions(userRepository, cartRepository, orderRepository, inventoryService, paymentService);
	}

	private static Stream<String> invalidKeys() {
		return Stream.of(null, "", " ", "x".repeat(101));
	}

	private Order existingOrder() {
		Order order = Order.builder().user(user).paymentMethod(PaymentMethod.CARD)
				.paymentReference("payment-reference").idempotencyKey(KEY)
				.items(List.of(OrderItem.builder().book(book).quantity(1).build())).build();
		ReflectionTestUtils.setField(order, "id", 10L);
		return order;
	}
}
