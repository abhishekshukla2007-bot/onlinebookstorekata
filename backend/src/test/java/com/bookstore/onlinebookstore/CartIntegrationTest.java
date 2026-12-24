package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;
import com.bookstore.auth.service.JwtService;
import com.bookstore.cart.repository.CartRepository;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.repository.BookRepository;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CartIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private BookRepository bookRepository;

	@Autowired
	private CartRepository cartRepository;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private final List<Long> userIds = new ArrayList<>();
	private Long bookId;

	@BeforeEach
	void setUp() {
		bookId = bookRepository.saveAndFlush(new Book("9780134685991", "Effective Java", "Joshua Bloch",
				new BigDecimal("45.99"), 10)).getId();
	}

	@AfterEach
	void cleanUp() {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			for (Long userId : userIds) {
				jdbcTemplate.update("DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE user_id = ?)", userId);
				jdbcTemplate.update("DELETE FROM orders WHERE user_id = ?", userId);
				cartRepository.findByUserId(userId).ifPresent(cartRepository::delete);
			}
			cartRepository.flush();
			userRepository.deleteAllById(userIds);
			if (bookId != null) {
				bookRepository.deleteById(bookId);
			}
		});
	}

	@Test
	void authenticatedOperationsPersistAndRemainIsolatedWithoutChangingStock() throws Exception {
		long firstUser = createUser();
		long secondUser = createUser();
		String firstToken = token(firstUser);
		String secondToken = token(secondUser);

		mockMvc.perform(get("/api/v1/cart").header("Authorization", firstToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isEmpty());

		add(firstToken, 2);
		add(secondToken, 1);
		assertStockUnchanged();

		mockMvc.perform(put("/api/v1/cart/items/{bookId}", bookId).header("Authorization", firstToken)
						.contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(137.97));
		assertEquals(3, storedQuantity(firstUser));
		assertEquals(1, storedQuantity(secondUser));
		assertStockUnchanged();

		mockMvc.perform(get("/api/v1/cart").header("Authorization", secondToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].quantity").value(1))
				.andExpect(jsonPath("$.total").value(45.99));

		mockMvc.perform(delete("/api/v1/cart/items/{bookId}", bookId).header("Authorization", firstToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isEmpty());
		mockMvc.perform(get("/api/v1/cart").header("Authorization", firstToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isEmpty())
				.andExpect(jsonPath("$.total").value(0));
		assertEquals(0, itemCount(firstUser));
		assertEquals(1, storedQuantity(secondUser));
		assertStockUnchanged();
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void concurrentAdditionsCreateOneCartAndPreserveEveryQuantity(boolean existingCart) throws Exception {
		long userId = createUser();
		String authorization = token(userId);
		if (existingCart) {
			add(authorization, 1);
		}
		var ready = new CountDownLatch(2);
		var start = new CountDownLatch(1);

		try (var executor = Executors.newFixedThreadPool(2)) {
			Callable<Integer> request = () -> {
				ready.countDown();
				assertTrue(start.await(10, TimeUnit.SECONDS));
				return mockMvc.perform(post("/api/v1/cart/items").header("Authorization", authorization)
								.contentType(MediaType.APPLICATION_JSON).content(addBody(2)))
						.andReturn().getResponse().getStatus();
			};
			var first = executor.submit(request);
			var second = executor.submit(request);
			try {
				assertTrue(ready.await(10, TimeUnit.SECONDS));
			}
			finally {
				start.countDown();
			}
			assertEquals(200, first.get(30, TimeUnit.SECONDS));
			assertEquals(200, second.get(30, TimeUnit.SECONDS));
		}

		int expectedQuantity = existingCart ? 5 : 4;
		assertEquals(1, jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM carts WHERE user_id = ?", Integer.class, userId));
		assertEquals(1, itemCount(userId));
		assertEquals(expectedQuantity, storedQuantity(userId));
		mockMvc.perform(get("/api/v1/cart").header("Authorization", authorization))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].quantity").value(expectedQuantity))
				.andExpect(jsonPath("$.total").value(existingCart ? 229.95 : 183.96));
		assertStockUnchanged();
	}

	@Test
	void checkoutReplayAndPaymentMethodConflictPreserveOrderCartAndStock() throws Exception {
		long userId = createUser();
		String authorization = token(userId);
		add(authorization, 2);

		var first = mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", authorization)
						.header("Idempotency-Key", "same-key").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].quantity").value(2))
				.andReturn().getResponse().getContentAsString();
		Number orderId = JsonPath.read(first, "$.id");
		assertEquals(8, bookRepository.findById(bookId).orElseThrow().getAvailableStock());
		assertEquals(0, itemCount(userId));

		add(authorization, 1);
		mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", authorization)
						.header("Idempotency-Key", "same-key").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}"))
				.andExpect(status().isOk())
				.andExpect(content().json(first));
		mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", authorization)
						.header("Idempotency-Key", "same-key").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"UPI\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.title").value("Idempotency conflict"));

		assertEquals(8, bookRepository.findById(bookId).orElseThrow().getAvailableStock());
		assertEquals(1, storedQuantity(userId));
		assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id = ?",
				Integer.class, userId));
		assertEquals(2, jdbcTemplate.queryForObject("SELECT quantity FROM order_items WHERE order_id = ? AND book_id = ?",
				Integer.class, orderId.longValue(), bookId));
	}

	@Test
	void checkoutAcceptsMaximumLengthIdempotencyKeyAndRejectsLongerKey() throws Exception {
		long userId = createUser();
		String authorization = token(userId);
		String key = "k".repeat(100);
		add(authorization, 1);

		mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", authorization)
						.header("Idempotency-Key", key + "x").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}"))
				.andExpect(status().isBadRequest());
		assertStockUnchanged();
		assertEquals(1, storedQuantity(userId));

		mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", authorization)
						.header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}"))
				.andExpect(status().isOk());

		assertEquals(key, jdbcTemplate.queryForObject("SELECT idempotency_key FROM orders WHERE user_id = ?",
				String.class, userId));
		assertEquals(9, bookRepository.findById(bookId).orElseThrow().getAvailableStock());
		assertEquals(0, itemCount(userId));
	}

	@Test
	void checkoutRejectsEmptyCartWithoutChangingStockOrCreatingOrder() throws Exception {
		long userId = createUser();
		String authorization = token(userId);
		add(authorization, 1);
		mockMvc.perform(delete("/api/v1/cart/items/{bookId}", bookId).header("Authorization", authorization))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", authorization)
						.header("Idempotency-Key", "empty-key").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.title").value("Empty cart"));

		assertStockUnchanged();
		assertEquals(0, itemCount(userId));
		assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id = ?",
				Integer.class, userId));
	}

	@Test
	void orderRetrievalAndHistoryAreIsolatedByJwtUser() throws Exception {
		long ownerId = createUser();
		long otherId = createUser();
		String ownerToken = token(ownerId);
		String otherToken = token(otherId);
		add(ownerToken, 2);
		var response = mockMvc.perform(post("/api/v1/orders/checkout").header("Authorization", ownerToken)
						.header("Idempotency-Key", "owner-key").contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentMethod\":\"CARD\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		Number orderId = JsonPath.read(response, "$.id");

		mockMvc.perform(get("/api/v1/orders/{id}", orderId.longValue()).header("Authorization", ownerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(orderId.longValue()));
		mockMvc.perform(get("/api/v1/orders/{id}", orderId.longValue()).header("Authorization", otherToken))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.title").value("Order not found"));
		mockMvc.perform(get("/api/v1/orders").header("Authorization", ownerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(orderId.longValue()));
		mockMvc.perform(get("/api/v1/orders").header("Authorization", otherToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isEmpty())
				.andExpect(jsonPath("$.totalElements").value(0));
	}

	private long createUser() {
		long id = userRepository.saveAndFlush(
				new User("Cart Reader", UUID.randomUUID() + "@example.com", "password-hash")).getId();
		userIds.add(id);
		return id;
	}

	private String token(long userId) {
		return "Bearer " + jwtService.generateToken(userId).accessToken();
	}

	private void add(String authorization, int quantity) throws Exception {
		mockMvc.perform(post("/api/v1/cart/items").header("Authorization", authorization)
						.contentType(MediaType.APPLICATION_JSON).content(addBody(quantity)))
				.andExpect(status().isOk());
	}

	private String addBody(int quantity) {
		return "{\"bookId\":" + bookId + ",\"quantity\":" + quantity + "}";
	}

	private int storedQuantity(long userId) {
		return jdbcTemplate.queryForObject(
				"SELECT i.quantity FROM cart_items i JOIN carts c ON c.id = i.cart_id "
						+ "WHERE c.user_id = ? AND i.book_id = ?", Integer.class, userId, bookId);
	}

	private int itemCount(long userId) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM cart_items i JOIN carts c ON c.id = i.cart_id WHERE c.user_id = ?",
				Integer.class, userId);
	}

	private void assertStockUnchanged() {
		assertEquals(10, bookRepository.findById(bookId).orElseThrow().getAvailableStock());
	}
}
