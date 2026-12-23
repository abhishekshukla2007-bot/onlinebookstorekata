package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import com.bookstore.auth.service.JwtService;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.OrderItemResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.IdempotencyConflictException;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.exception.PaymentFailedException;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.order.service.OrderService;
import com.bookstore.payment.enums.PaymentMethod;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderControllerTest {

	private static final long USER_ID = 42L;
	private static final String KEY = "checkout-key";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private CheckoutService checkoutService;

	@MockitoBean
	private OrderService orderService;

	@Test
	void checksOutUsingJwtSubjectAndIdempotencyHeader() throws Exception {
		when(checkoutService.checkout(USER_ID, KEY, new CheckoutRequest(PaymentMethod.CARD)))
				.thenReturn(order());

		var result = mockMvc.perform(authenticated(checkout()))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.id").value(10))
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.paymentMethod").value("CARD"))
				.andExpect(jsonPath("$.paymentReference").value("payment-reference"))
				.andExpect(jsonPath("$.totalAmount").value(91.98))
				.andExpect(jsonPath("$.createdAt").value("2026-01-01T10:00:00Z"))
				.andExpect(jsonPath("$.items[0].bookId").value(1))
				.andExpect(jsonPath("$.items[0].title").value("Effective Java"))
				.andExpect(jsonPath("$.items[0].price").value(45.99))
				.andExpect(jsonPath("$.items[0].quantity").value(2))
				.andExpect(jsonPath("$.items[0].subtotal").value(91.98))
				.andReturn();

		assertNull(result.getRequest().getSession(false));
		verify(checkoutService).checkout(USER_ID, KEY, new CheckoutRequest(PaymentMethod.CARD));
		verifyNoInteractions(orderService);
	}

	@Test
	void retrievesOrderForJwtSubject() throws Exception {
		when(orderService.getOrder(USER_ID, 10L)).thenReturn(order());

		mockMvc.perform(authenticated(get("/api/v1/orders/10")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(10))
				.andExpect(jsonPath("$.items[0].bookId").value(1));

		verify(orderService).getOrder(USER_ID, 10L);
		verifyNoInteractions(checkoutService);
	}

	@Test
	void returnsNotFoundForMissingOrUnownedOrder() throws Exception {
		when(orderService.getOrder(USER_ID, 99L)).thenThrow(new OrderNotFoundException(99L));

		mockMvc.perform(authenticated(get("/api/v1/orders/99")))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Order not found"))
				.andExpect(jsonPath("$.status").value(404));

		verify(orderService).getOrder(USER_ID, 99L);
		verifyNoInteractions(checkoutService);
	}

	@Test
	void forwardsPaginationAndReturnsHistoryMetadata() throws Exception {
		Pageable pageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
		when(orderService.getOrders(USER_ID, pageable))
				.thenReturn(new PageResponse<>(List.of(order()), 1, 2, 5, 3));

		mockMvc.perform(authenticated(get("/api/v1/orders").param("page", "1")
						.param("size", "2").param("sort", "createdAt,desc")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(10))
				.andExpect(jsonPath("$.pageNumber").value(1))
				.andExpect(jsonPath("$.pageSize").value(2))
				.andExpect(jsonPath("$.totalElements").value(5))
				.andExpect(jsonPath("$.totalPages").value(3));

		verify(orderService).getOrders(USER_ID, pageable);
		verifyNoInteractions(checkoutService);
	}

	@Test
	void defaultsToStableDescendingHistoryOrder() throws Exception {
		Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
		when(orderService.getOrders(USER_ID, pageable)).thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0));

		mockMvc.perform(authenticated(get("/api/v1/orders")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isEmpty());

		verify(orderService).getOrders(USER_ID, pageable);
		verifyNoInteractions(checkoutService);
	}

	@ParameterizedTest
	@MethodSource("unauthorizedRequests")
	void rejectsMissingOrInvalidJwt(String operation, String token) throws Exception {
		MockHttpServletRequestBuilder request = request(operation);
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}

		mockMvc.perform(request).andExpect(status().isUnauthorized());
		verifyNoInteractions(checkoutService, orderService);
	}

	static Stream<Arguments> unauthorizedRequests() {
		return Stream.of("checkout", "order", "history").flatMap(operation ->
				Stream.of(Arguments.of(operation, null), Arguments.of(operation, "invalid-token")));
	}

	@Test
	void rejectsCheckoutWithoutIdempotencyHeader() throws Exception {
		mockMvc.perform(authenticated(post("/api/v1/orders/checkout").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}")))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(checkoutService, orderService);
	}

	@ParameterizedTest
	@MethodSource("invalidIdempotencyKeys")
	void rejectsInvalidIdempotencyHeader(String key) throws Exception {
		mockMvc.perform(authenticated(post("/api/v1/orders/checkout").header("Idempotency-Key", key)
						.contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CARD\"}")))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(checkoutService, orderService);
	}

	static Stream<String> invalidIdempotencyKeys() {
		return Stream.of("", " ", "x".repeat(101));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"paymentMethod\":null}", "{\"paymentMethod\":\"INVALID\"}", "{"})
	void rejectsInvalidCheckoutBody(String body) throws Exception {
		mockMvc.perform(authenticated(checkout().content(body)))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(checkoutService, orderService);
	}

	@ParameterizedTest
	@ValueSource(strings = {"0", "-1", "abc", "9223372036854775808"})
	void rejectsInvalidOrderId(String id) throws Exception {
		mockMvc.perform(authenticated(get("/api/v1/orders/{id}", id)))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(checkoutService, orderService);
	}

	@ParameterizedTest
	@MethodSource("invalidPagination")
	void rejectsInvalidPagination(String parameter, String value) throws Exception {
		mockMvc.perform(authenticated(get("/api/v1/orders").param(parameter, value)))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(checkoutService, orderService);
	}

	static Stream<Arguments> invalidPagination() {
		return Stream.of(Arguments.of("page", "-1"), Arguments.of("page", "abc"),
				Arguments.of("size", "0"), Arguments.of("size", "101"), Arguments.of("size", "abc"));
	}

	@Test
	void rejectsConflictingSortRatherThanChangingHistoryOrder() throws Exception {
		mockMvc.perform(authenticated(get("/api/v1/orders").param("sort", "createdAt,asc")))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(checkoutService, orderService);
	}

	@ParameterizedTest
	@MethodSource("checkoutFailures")
	void returnsConflictForCheckoutFailures(RuntimeException exception, String title) throws Exception {
		when(checkoutService.checkout(USER_ID, KEY, new CheckoutRequest(PaymentMethod.CARD))).thenThrow(exception);

		mockMvc.perform(authenticated(checkout()))
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value(title))
				.andExpect(jsonPath("$.status").value(409));
	}

	static Stream<Arguments> checkoutFailures() {
		return Stream.of(Arguments.of(new EmptyCartException(), "Empty cart"),
				Arguments.of(new PaymentFailedException(), "Payment failed"),
				Arguments.of(new IdempotencyConflictException(), "Idempotency conflict"));
	}

	private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
		return request.header("Authorization", "Bearer " + jwtService.generateToken(USER_ID).accessToken());
	}

	private MockHttpServletRequestBuilder checkout() {
		return post("/api/v1/orders/checkout").header("Idempotency-Key", KEY)
				.contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CARD\"}");
	}

	private MockHttpServletRequestBuilder request(String operation) {
		return switch (operation) {
			case "checkout" -> checkout();
			case "order" -> get("/api/v1/orders/10");
			case "history" -> get("/api/v1/orders");
			default -> throw new AssertionError(operation);
		};
	}

	private OrderResponse order() {
		return new OrderResponse(10L, OrderStatus.CONFIRMED, PaymentMethod.CARD, "payment-reference",
				new BigDecimal("91.98"), Instant.parse("2026-01-01T10:00:00Z"),
				List.of(new OrderItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2,
						new BigDecimal("91.98"))));
	}
}
