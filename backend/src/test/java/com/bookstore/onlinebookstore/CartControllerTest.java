package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.auth.service.JwtService;
import com.bookstore.cart.dto.CartItemRequest;
import com.bookstore.cart.dto.CartItemResponse;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.dto.UpdateCartItemRequest;
import com.bookstore.cart.exception.CartItemNotFoundException;
import com.bookstore.cart.service.CartService;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.exception.InsufficientStockException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CartControllerTest {

	private static final long USER_ID = 42L;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private CartService service;

	@ParameterizedTest
	@ValueSource(strings = {"get", "add", "update", "remove"})
	void returnsCartAndUsesJwtSubjectAsUserId(String operation) throws Exception {
		var response = new CartResponse(10L, List.of(new CartItemResponse(
				1L, "Effective Java", new BigDecimal("45.99"), 2, new BigDecimal("91.98"))),
				new BigDecimal("91.98"));
		switch (operation) {
			case "get" -> when(service.getCart(USER_ID)).thenReturn(response);
			case "add" -> when(service.addItem(USER_ID, new CartItemRequest(1L, 2))).thenReturn(response);
			case "update" -> when(service.updateItem(USER_ID, 1L, new UpdateCartItemRequest(2))).thenReturn(response);
			case "remove" -> when(service.removeItem(USER_ID, 1L)).thenReturn(response);
			default -> throw new AssertionError(operation);
		}

		var result = mockMvc.perform(authenticated(request(operation)))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.id").value(10))
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].bookId").value(1))
				.andExpect(jsonPath("$.items[0].title").value("Effective Java"))
				.andExpect(jsonPath("$.items[0].price").value(45.99))
				.andExpect(jsonPath("$.items[0].quantity").value(2))
				.andExpect(jsonPath("$.items[0].subtotal").value(91.98))
				.andExpect(jsonPath("$.total").value(91.98))
				.andReturn();

		assertNull(result.getRequest().getSession(false));
		switch (operation) {
			case "get" -> verify(service).getCart(USER_ID);
			case "add" -> verify(service).addItem(USER_ID, new CartItemRequest(1L, 2));
			case "update" -> verify(service).updateItem(USER_ID, 1L, new UpdateCartItemRequest(2));
			case "remove" -> verify(service).removeItem(USER_ID, 1L);
			default -> throw new AssertionError(operation);
		}
	}

	@Test
	void returnsEmptyCart() throws Exception {
		when(service.getCart(USER_ID)).thenReturn(new CartResponse(null, List.of(), BigDecimal.ZERO));

		mockMvc.perform(authenticated(get("/api/v1/cart")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isEmpty())
				.andExpect(jsonPath("$.total").value(0));
		verify(service).getCart(USER_ID);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/unknown", "/api/v1/cart-other", "/test/protected"})
	void deniesOtherPathsEvenWithValidJwt(String path) throws Exception {
		mockMvc.perform(authenticated(get(path))).andExpect(status().isForbidden());
		verifyNoInteractions(service);
	}

	@ParameterizedTest
	@MethodSource("unauthorizedRequests")
	void rejectsMissingOrInvalidBearerToken(String operation, String token) throws Exception {
		var request = request(operation);
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}

		mockMvc.perform(request).andExpect(status().isUnauthorized());
		verifyNoInteractions(service);
	}

	static Stream<Arguments> unauthorizedRequests() {
		return Stream.of("get", "add", "update", "remove")
				.flatMap(operation -> Stream.of(
						Arguments.of(operation, null), Arguments.of(operation, "invalid-token")));
	}

	@ParameterizedTest
	@MethodSource("invalidBodies")
	void rejectsInvalidRequestBody(String operation, String body) throws Exception {
		mockMvc.perform(authenticated(request(operation).content(body)))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Invalid request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("One or more request values are invalid."));
		verifyNoInteractions(service);
	}

	static Stream<Arguments> invalidBodies() {
		return Stream.of(
				Arguments.of("add", "{\"quantity\":2}"),
				Arguments.of("add", "{\"bookId\":null,\"quantity\":2}"),
				Arguments.of("add", "{\"bookId\":0,\"quantity\":2}"),
				Arguments.of("add", "{\"bookId\":-1,\"quantity\":2}"),
				Arguments.of("add", "{\"bookId\":1}"),
				Arguments.of("add", "{\"bookId\":1,\"quantity\":0}"),
				Arguments.of("add", "{\"bookId\":1,\"quantity\":-1}"),
				Arguments.of("add", "{"),
				Arguments.of("update", "{}"),
				Arguments.of("update", "{\"quantity\":null}"),
				Arguments.of("update", "{\"quantity\":0}"),
				Arguments.of("update", "{\"quantity\":-1}"),
				Arguments.of("update", "{"));
	}

	@ParameterizedTest
	@MethodSource("invalidPaths")
	void rejectsInvalidBookIdInPath(String operation, String bookId) throws Exception {
		var request = operation.equals("update")
				? put("/api/v1/cart/items/{bookId}", bookId)
						.contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}")
				: delete("/api/v1/cart/items/{bookId}", bookId);

		mockMvc.perform(authenticated(request))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(400));
		verifyNoInteractions(service);
	}

	static Stream<Arguments> invalidPaths() {
		return Stream.of("update", "remove").flatMap(operation ->
				Stream.of("0", "-1", "abc", "9223372036854775808")
						.map(id -> Arguments.of(operation, id)));
	}

	@ParameterizedTest
	@MethodSource("serviceErrors")
	void returnsExpectedProblemResponse(String operation, RuntimeException exception,
			int expectedStatus, String title, String detail) throws Exception {
		switch (operation) {
			case "add" -> when(service.addItem(USER_ID, new CartItemRequest(1L, 2))).thenThrow(exception);
			case "update" -> when(service.updateItem(USER_ID, 1L, new UpdateCartItemRequest(2))).thenThrow(exception);
			case "remove" -> when(service.removeItem(USER_ID, 1L)).thenThrow(exception);
			default -> throw new AssertionError(operation);
		}

		mockMvc.perform(authenticated(request(operation)))
				.andExpect(status().is(expectedStatus))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(expectedStatus))
				.andExpect(jsonPath("$.title").value(title))
				.andExpect(jsonPath("$.detail").value(detail))
				.andExpect(jsonPath("$.exception").doesNotExist())
				.andExpect(jsonPath("$.trace").doesNotExist());
	}

	static Stream<Arguments> serviceErrors() {
		return Stream.concat(Stream.of(
				Arguments.of("add", new BookNotFoundException(1L), 404,
						"Book not found", "The requested book was not found."),
				Arguments.of("add", new InsufficientStockException(1L), 409,
						"Insufficient stock", "The requested quantity is not available."),
				Arguments.of("update", new InsufficientStockException(1L), 409,
						"Insufficient stock", "The requested quantity is not available."),
				Arguments.of("update", new CartItemNotFoundException(1L), 404,
						"Cart item not found", "The requested cart item was not found."),
				Arguments.of("remove", new CartItemNotFoundException(1L), 404,
						"Cart item not found", "The requested cart item was not found.")),
				Stream.of("add", "update", "remove").map(operation ->
						Arguments.of(operation, new InvalidCredentialsException(), 401,
								"Invalid credentials", "Invalid credentials.")));
	}

	private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
		return request.header("Authorization", "Bearer " + jwtService.generateToken(USER_ID).accessToken());
	}

	private MockHttpServletRequestBuilder request(String operation) {
		return switch (operation) {
			case "get" -> get("/api/v1/cart");
			case "add" -> post("/api/v1/cart/items").contentType(MediaType.APPLICATION_JSON)
					.content("{\"bookId\":1,\"quantity\":2}");
			case "update" -> put("/api/v1/cart/items/1").contentType(MediaType.APPLICATION_JSON)
					.content("{\"quantity\":2}");
			case "remove" -> delete("/api/v1/cart/items/1");
			default -> throw new AssertionError(operation);
		};
	}
}
