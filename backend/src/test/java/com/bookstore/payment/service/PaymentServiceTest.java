package com.bookstore.payment.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.payment.dto.PaymentResult;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.factory.PaymentStrategyFactory;
import com.bookstore.payment.strategy.PaymentStrategy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

	@Mock
	private PaymentStrategyFactory factory;

	@Mock
	private PaymentStrategy strategy;

	@InjectMocks
	private PaymentService service;

	@ParameterizedTest
	@EnumSource(value = PaymentMethod.class, names = {"CARD", "UPI"})
	void delegatesValidPaymentToSelectedStrategy(PaymentMethod method) {
		var amount = new BigDecimal("45.99");
		var expected = new PaymentResult(true, method.name() + "-reference");
		when(factory.getStrategy(method)).thenReturn(strategy);
		when(strategy.processPayment(amount)).thenReturn(expected);

		var result = service.processPayment(method, amount);

		assertSame(expected, result);
		verify(factory).getStrategy(method);
		verify(strategy).processPayment(amount);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"0", "0.00", "-0.01", "-10"})
	void rejectsMissingOrNonPositiveAmountBeforeResolvingStrategy(String amount) {
		BigDecimal value = amount == null ? null : new BigDecimal(amount);

		assertThrows(InvalidRequestException.class, () -> service.processPayment(PaymentMethod.CARD, value));

		verifyNoInteractions(factory, strategy);
	}

	@Test
	void propagatesUnsupportedPaymentMethodWithoutProcessingPayment() {
		var failure = new InvalidRequestException("Unsupported payment method");
		when(factory.getStrategy(PaymentMethod.UPI)).thenThrow(failure);

		var actual = assertThrows(InvalidRequestException.class,
				() -> service.processPayment(PaymentMethod.UPI, BigDecimal.ONE));

		assertSame(failure, actual);
		verify(factory).getStrategy(PaymentMethod.UPI);
		verifyNoInteractions(strategy);
	}

	@Test
	void returnsUnsuccessfulResultUnchanged() {
		var failure = new PaymentResult(false, "declined-reference");
		when(factory.getStrategy(PaymentMethod.CARD)).thenReturn(strategy);
		when(strategy.processPayment(BigDecimal.TEN)).thenReturn(failure);

		var result = service.processPayment(PaymentMethod.CARD, BigDecimal.TEN);

		assertSame(failure, result);
		verify(factory).getStrategy(PaymentMethod.CARD);
		verify(strategy).processPayment(BigDecimal.TEN);
	}
}
