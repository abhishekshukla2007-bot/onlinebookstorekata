package com.bookstore.cart.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CartDtoTest {

	private static ValidatorFactory validatorFactory;
	private static Validator validator;

	@BeforeAll
	static void setUpValidator() {
		validatorFactory = Validation.buildDefaultValidatorFactory();
		validator = validatorFactory.getValidator();
	}

	@AfterAll
	static void closeValidator() {
		validatorFactory.close();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(longs = {0, -1})
	void rejectsMissingOrNonPositiveBookId(Long bookId) {
		var violations = validator.validate(new CartItemRequest(bookId, 1));

		assertEquals(1, violations.size());
		assertEquals("bookId", violations.iterator().next().getPropertyPath().toString());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void rejectsNonPositiveQuantity(int quantity) {
		var violations = validator.validate(new CartItemRequest(1L, quantity));

		assertEquals(1, violations.size());
		assertEquals("quantity", violations.iterator().next().getPropertyPath().toString());
	}

	@Test
	void acceptsPositiveBookIdAndQuantity() {
		assertTrue(validator.validate(new CartItemRequest(1L, 1)).isEmpty());
	}

	@Test
	void reportsBothInvalidFields() {
		var fields = validator.validate(new CartItemRequest(0L, 0)).stream()
				.map(violation -> violation.getPropertyPath().toString())
				.collect(Collectors.toSet());

		assertEquals(Set.of("bookId", "quantity"), fields);
	}

	@Test
	void responseDefensivelyCopiesItemsAndIncludesMonetaryAmounts() {
		var item = new CartItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2,
				new BigDecimal("91.98"));
		var items = new ArrayList<>(List.of(item));
		var response = new CartResponse(1L, items, new BigDecimal("91.98"));

		items.clear();

		assertEquals(List.of(item), response.items());
		assertEquals(new BigDecimal("91.98"), response.items().getFirst().subtotal());
		assertEquals(new BigDecimal("91.98"), response.total());
		assertThrows(UnsupportedOperationException.class, () -> response.items().clear());
	}
}
