package com.bookstore.payment.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.stream.Stream;

import com.bookstore.payment.enums.PaymentMethod;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PaymentStrategyTest {

	@ParameterizedTest
	@MethodSource("strategies")
	void supportsMethodAndReturnsSuccessfulPaymentReferences(
			PaymentStrategy strategy, PaymentMethod expectedMethod) {
		assertEquals(expectedMethod, strategy.getPaymentMethod());

		var first = strategy.processPayment(new BigDecimal("45.99"));
		var second = strategy.processPayment(new BigDecimal("45.99"));

		assertTrue(first.successful());
		assertTrue(second.successful());
		String prefix = expectedMethod.name() + "-";
		assertTrue(first.paymentReference().startsWith(prefix));
		assertTrue(second.paymentReference().startsWith(prefix));
		assertEquals(4, UUID.fromString(first.paymentReference().substring(prefix.length())).version());
		assertEquals(4, UUID.fromString(second.paymentReference().substring(prefix.length())).version());
		assertNotEquals(first.paymentReference(), second.paymentReference());
	}

	static Stream<Arguments> strategies() {
		return Stream.of(
				Arguments.of(new CardPaymentStrategy(), PaymentMethod.CARD),
				Arguments.of(new UpiPaymentStrategy(), PaymentMethod.UPI));
	}
}
