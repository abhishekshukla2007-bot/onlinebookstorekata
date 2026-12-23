package com.bookstore.common.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.cart.exception.CartItemNotFoundException;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.IdempotencyConflictException;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.exception.PaymentFailedException;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
				.setControllerAdvice(new GlobalExceptionHandler()).build();
	}

	@Test
	void handlesInvalidRequestBody() throws Exception {
		mockMvc.perform(post("/test").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\", \"quantity\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("One or more request values are invalid."))
				.andExpect(jsonPath("$.errors.length()").value(2))
				.andExpect(jsonPath("$.errors[?(@.field == 'name')].message").value("must not be blank"))
				.andExpect(jsonPath("$.errors[?(@.field == 'quantity')].message").value("must be greater than or equal to 1"))
				.andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
	}

	@Test
	void includesBodyFieldErrorsDuringMethodValidation() throws Exception {
		mockMvc.perform(post("/test/method").param("page", "0").contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\", \"quantity\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.length()").value(2))
				.andExpect(jsonPath("$.errors[?(@.field == 'name')].message").value("must not be blank"))
				.andExpect(jsonPath("$.errors[?(@.field == 'quantity')].message").value("must be greater than or equal to 1"));
	}

	@Test
	void handlesMalformedRequestBody() throws Exception {
		mockMvc.perform(post("/test").contentType(MediaType.APPLICATION_JSON).content("{"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("One or more request values are invalid."));
	}

	@Test
	void handlesMissingParameter() throws Exception {
		mockMvc.perform(get("/test"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("One or more request values are invalid."));
	}

	@Test
	void hidesUnexpectedResponseStatusReasons() throws Exception {
		mockMvc.perform(get("/test/error"))
				.andExpect(status().isInternalServerError())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("The request could not be completed."))
				.andExpect(jsonPath("$.trace").doesNotExist());
	}

	@Test
	void returnsGenericInvalidCredentialsProblem() throws Exception {
		mockMvc.perform(get("/test/credentials"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("Invalid credentials."))
				.andExpect(jsonPath("$.status").value(401));
	}

	record Input(@NotBlank String name, @Min(1) int quantity) {
	}

	@Test
	void returnsNotFoundForMissingCartItem() throws Exception {
		mockMvc.perform(get("/test/cart-item"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Cart item not found"))
				.andExpect(jsonPath("$.detail").value("The requested cart item was not found."))
				.andExpect(jsonPath("$.status").value(404));
	}

	@Test
	void returnsNotFoundForMissingOrder() throws Exception {
		mockMvc.perform(get("/test/order"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Order not found"))
				.andExpect(jsonPath("$.detail").value("The requested order was not found."))
				.andExpect(jsonPath("$.status").value(404));
	}

	@ParameterizedTest
	@CsvSource({
			"empty, Empty cart, The cart is empty.",
			"payment, Payment failed, The payment could not be completed.",
			"idempotency, Idempotency conflict, The idempotency key conflicts with an existing request."
	})
	void returnsConflictForCheckoutFailures(String failure, String title, String detail) throws Exception {
		mockMvc.perform(get("/test/checkout-failure").param("failure", failure))
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value(title))
				.andExpect(jsonPath("$.detail").value(detail))
				.andExpect(jsonPath("$.status").value(409));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"paymentMethod\":null}", "{\"paymentMethod\":\"INVALID\"}"})
	void rejectsMissingOrInvalidCheckoutPaymentMethod(String body) throws Exception {
		mockMvc.perform(post("/test/checkout").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	@ParameterizedTest
	@ValueSource(strings = {"CARD", "UPI"})
	void acceptsSupportedCheckoutPaymentMethods(String method) throws Exception {
		mockMvc.perform(post("/test/checkout").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"" + method + "\"}"))
				.andExpect(status().isOk());
	}

	@RestController
	static class TestController {

		@GetMapping("/test/checkout-failure")
		void checkoutFailure(@RequestParam String failure) {
			switch (failure) {
				case "empty" -> throw new EmptyCartException();
				case "payment" -> throw new PaymentFailedException();
				case "idempotency" -> throw new IdempotencyConflictException();
				default -> throw new IllegalArgumentException("Unexpected test failure type");
			}
		}

		@PostMapping("/test/checkout")
		void checkout(@Valid @RequestBody CheckoutRequest request) {
		}

		@GetMapping("/test/order")
		void order() {
			throw new OrderNotFoundException(1L);
		}

		@GetMapping("/test/cart-item")
		void cartItem() {
			throw new CartItemNotFoundException(1L);
		}

		@GetMapping("/test/credentials")
		void credentials() {
			throw new InvalidCredentialsException();
		}

		@PostMapping("/test")
		void post(@Valid @RequestBody Input input) {
		}

		@PostMapping("/test/method")
		void postWithMethodValidation(@RequestParam("page") @Min(0) int page, @Valid @RequestBody Input input) {
		}

		@GetMapping("/test")
		void get(@RequestParam("name") String name) {
		}

		@GetMapping("/test/error")
		void error() {
			throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "internal detail");
		}
	}
}
