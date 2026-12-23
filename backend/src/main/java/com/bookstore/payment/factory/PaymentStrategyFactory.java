package com.bookstore.payment.factory;

import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.payment.enums.PaymentMethod;
import com.bookstore.payment.strategy.PaymentStrategy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class PaymentStrategyFactory {

	private final Map<PaymentMethod, PaymentStrategy> strategies;

	public PaymentStrategyFactory(
		List<PaymentStrategy> paymentStrategies) {

		this.strategies = paymentStrategies.stream()
			.collect(Collectors.toUnmodifiableMap(
				PaymentStrategy::getPaymentMethod,
				Function.identity()
			));
	}

	public PaymentStrategy getStrategy(PaymentMethod method) {

		if (method == null) {
			throw new InvalidRequestException(
				"Payment method is required");
		}

		PaymentStrategy strategy = strategies.get(method);

		if (strategy == null) {
			throw new InvalidRequestException(
				"Unsupported payment method: " + method);
		}

		return strategy;
	}
}
