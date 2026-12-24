package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegistrationIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoSpyBean
	private UserRepository repository;

	@Autowired
	private PasswordEncoder encoder;

	@Test
	void persistsEncodedPasswordAndRejectsNormalizedDuplicate() throws Exception {
		try {
			register("Integration@Example.COM", 201);
			var user = repository.findByEmail("integration@example.com").orElseThrow();
			assertNotNull(user.getCreatedAt());
			assertEquals("Alex", user.getName());
			assertNotEquals("password123", user.getPasswordHash());
			assertTrue(encoder.matches("password123", user.getPasswordHash()));
			register("integration@example.com", 409);
		}
		finally {
			repository.findByEmail("integration@example.com").ifPresent(repository::delete);
		}
	}

	@Test
	void concurrentRegistrationsCreateExactlyOneUser() throws Exception {
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
			java.util.concurrent.Callable<Integer> request = () -> {
				ready.countDown();
				assertTrue(start.await(10, TimeUnit.SECONDS));
				return mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
								.content(body("concurrent@example.com")))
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
			assertEquals(List.of(201, 409),
					java.util.stream.Stream.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS))
							.sorted().toList());
			assertEquals(1, repository.findAll().stream()
					.filter(user -> user.getEmail().equals("concurrent@example.com")).count());
		}
		finally {
			repository.findByEmail("concurrent@example.com").ifPresent(repository::delete);
		}
	}

	@Test
	void duplicateDetectedByDatabaseAfterPrecheckReturnsConflict() throws Exception {
		String email = "registration-race@example.com";
		try {
			repository.saveAndFlush(new User("First", email, "password-hash"));
			doReturn(false).when(repository).existsByEmail(email);

			register(email, 409);

			assertEquals(1, repository.findAll().stream().filter(user -> user.getEmail().equals(email)).count());
		}
		finally {
			repository.findByEmail(email).ifPresent(repository::delete);
		}
	}

	private void register(String email, int expectedStatus) throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body(email)))
				.andExpect(status().is(expectedStatus));
	}

	private String body(String email) {
		return "{\"name\":\"Alex\",\"email\":\"" + email + "\",\"password\":\"password123\"}";
	}
}
