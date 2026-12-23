package com.bookstore.payment.strategy;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import com.bookstore.onlinebookstore.OnlinebookstoreApplication;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.service.PaymentService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = OnlinebookstoreApplication.class)
@ActiveProfiles("test")
class PaymentStrategyComponentTest {

	@Autowired
	private List<PaymentStrategy> strategies;

	@Autowired
	private PaymentService paymentService;

	@Test
	void discoversBothPaymentStrategiesAsComponents() {
		assertTrue(strategies.stream().anyMatch(strategy -> strategy.getPaymentMethod() == PaymentMethod.CARD));
		assertTrue(strategies.stream().anyMatch(strategy -> strategy.getPaymentMethod() == PaymentMethod.UPI));
	}

	@ParameterizedTest
	@EnumSource(value = PaymentMethod.class, names = {"CARD", "UPI"})
	void processesSimulatedPaymentsThroughConfiguredStrategies(PaymentMethod method) {
		var result = paymentService.processPayment(method, new BigDecimal("45.99"));

		assertTrue(result.successful());
		assertTrue(result.paymentReference().startsWith(method.name() + "-"));
	}
}
