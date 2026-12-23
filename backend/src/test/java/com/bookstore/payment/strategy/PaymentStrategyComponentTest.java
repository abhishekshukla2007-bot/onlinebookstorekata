package com.bookstore.payment.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.bookstore.onlinebookstore.OnlinebookstoreApplication;
import com.bookstore.payment.enums.PaymentMethod;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = OnlinebookstoreApplication.class)
@ActiveProfiles("test")
class PaymentStrategyComponentTest {

	@Autowired
	private List<PaymentStrategy> strategies;

	@Test
	void discoversBothPaymentStrategiesAsComponents() {
		assertEquals(2, strategies.size());
		assertEquals(Set.of(PaymentMethod.CARD, PaymentMethod.UPI), strategies.stream()
				.map(PaymentStrategy::getPaymentMethod)
				.collect(Collectors.toSet()));
	}
}
