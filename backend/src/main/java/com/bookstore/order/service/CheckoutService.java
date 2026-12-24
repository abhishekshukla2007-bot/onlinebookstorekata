package com.bookstore.order.service;

import static com.bookstore.order.entity.Order.MAX_IDEMPOTENCY_KEY_LENGTH;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.auth.repository.UserRepository;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.entity.CartItem;
import com.bookstore.cart.repository.CartRepository;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.service.InventoryService;
import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.entity.Order;
import com.bookstore.order.entity.OrderItem;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.IdempotencyConflictException;
import com.bookstore.order.exception.PaymentFailedException;
import com.bookstore.order.mapper.OrderMapper;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CheckoutService {

	private final UserRepository userRepository;
	private final CartRepository cartRepository;
	private final OrderRepository orderRepository;
	private final InventoryService inventoryService;
	private final PaymentService paymentService;

	@Transactional
	public OrderResponse checkout(
		Long userId,
		String idempotencyKey,
		CheckoutRequest request) {

		validateIdempotencyKey(idempotencyKey);

		if (request == null || request.paymentMethod() == null) {
			throw new InvalidRequestException(
				"Payment method is required");
		}

		User user = userRepository.findByIdForUpdate(userId)
			.orElseThrow(InvalidCredentialsException::new);

		Optional<Order> existingOrder =
			orderRepository.findByUserIdAndIdempotencyKey(
				userId, idempotencyKey);

		if (existingOrder.isPresent()) {

			Order order = existingOrder.get();

			if (order.getPaymentMethod() != request.paymentMethod()) {
				log.info("Checkout rejected: idempotency conflict for userId={}", userId);
				throw new IdempotencyConflictException();
			}

			log.info("Checkout replay: orderId={}, userId={}", order.getId(), userId);
			return OrderMapper.toResponse(order);
		}

		Cart cart = cartRepository.findByUserId(userId)
			.orElseThrow(EmptyCartException::new);

		if (cart.isEmpty()) {
			throw new EmptyCartException();
		}

		Map<Long, Integer> requestedQuantities =
			cart.getItems().stream()
				.collect(Collectors.toMap(
					item -> item.getBook().getId(),
					CartItem::getQuantity));

		Map<Long, Book> lockedBooks =
			inventoryService.lockAndValidateStock(
				requestedQuantities);

		List<OrderItem> orderItems =
			requestedQuantities.entrySet().stream()
				.map(entry -> OrderItem.builder()
					.book(lockedBooks.get(entry.getKey()))
					.quantity(entry.getValue())
					.build())
				.toList();

		BigDecimal totalAmount = orderItems.stream()
			.map(OrderItem::calculateSubtotal)
			.reduce(BigDecimal.ZERO, BigDecimal::add);

		PaymentResult paymentResult =
			paymentService.processPayment(
				request.paymentMethod(), totalAmount);

		if (!paymentResult.successful()) {
			log.warn("Checkout payment failed: userId={}, paymentMethod={}", userId, request.paymentMethod());
			throw new PaymentFailedException();
		}

		inventoryService.deductStock(
			lockedBooks, requestedQuantities);

		Order order = Order.builder()
			.user(user)
			.paymentMethod(request.paymentMethod())
			.paymentReference(paymentResult.paymentReference())
			.idempotencyKey(idempotencyKey)
			.items(orderItems)
			.build();

		Order savedOrder = orderRepository.saveAndFlush(order);

		cart.clear();

		log.info("Order prepared for commit: orderId={}, userId={}",
			savedOrder.getId(), userId);

		return OrderMapper.toResponse(savedOrder);
	}

	private void validateIdempotencyKey(String key) {

		if (key == null || key.isBlank()
			|| key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {

			throw new InvalidRequestException(
				"Idempotency key must contain 1 to " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
		}
	}

}
