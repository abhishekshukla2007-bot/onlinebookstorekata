package com.bookstore.payment.factory;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.strategy.CardPaymentStrategy;
import com.bookstore.payment.strategy.PaymentStrategy;
import com.bookstore.payment.strategy.UpiPaymentStrategy;

import org.junit.jupiter.api.Test;

class PaymentStrategyFactoryTest {

	@Test
	void resolvesRegisteredCardAndUpiStrategies() {
		var card = new CardPaymentStrategy();
		var upi = new UpiPaymentStrategy();
		var factory = new PaymentStrategyFactory(List.of(upi, card));

		assertSame(card, factory.getStrategy(PaymentMethod.CARD));
		assertSame(upi, factory.getStrategy(PaymentMethod.UPI));
	}

	@Test
	void rejectsNullPaymentMethod() {
		var factory = new PaymentStrategyFactory(List.of(new CardPaymentStrategy(), new UpiPaymentStrategy()));

		assertThrows(InvalidRequestException.class, () -> factory.getStrategy(null));
	}

	@Test
	void rejectsUnsupportedPaymentMethod() {
		var factory = new PaymentStrategyFactory(List.of(new CardPaymentStrategy()));

		assertThrows(InvalidRequestException.class, () -> factory.getStrategy(PaymentMethod.UPI));
	}

	@Test
	void rejectsDuplicateStrategiesForSameMethodAtRegistration() {
		PaymentStrategy first = mock(PaymentStrategy.class);
		PaymentStrategy duplicate = mock(PaymentStrategy.class);
		when(first.getPaymentMethod()).thenReturn(PaymentMethod.CARD);
		when(duplicate.getPaymentMethod()).thenReturn(PaymentMethod.CARD);

		assertThrows(IllegalStateException.class, () -> new PaymentStrategyFactory(List.of(first, duplicate)));
	}
}
