package com.bookstore.onlinebookstore;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.auth.dto.RegisterRequest;
import com.bookstore.auth.dto.RegisterResponse;
import com.bookstore.auth.exception.DuplicateEmailException;
import com.bookstore.auth.service.AuthService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AuthService service;

	@Test
	void registersWithoutAuthenticationOrCsrfToken() throws Exception {
		when(service.register(new RegisterRequest("Alex", "alex@example.com", "password123")))
				.thenReturn(new RegisterResponse(1L, "Alex", "alex@example.com"));
		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Alex\",\"email\":\"alex@example.com\",\"password\":\"password123\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(1))
				.andExpect(jsonPath("$.name").value("Alex"))
				.andExpect(jsonPath("$.email").value("alex@example.com"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void rejectsInvalidBodyWithoutCallingService() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\",\"email\":\"invalid\",\"password\":\"short\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.length()").value(3));
		verifyNoInteractions(service);
	}

	@Test
	void returnsConflictForDuplicateEmail() throws Exception {
		when(service.register(new RegisterRequest("Alex", "alex@example.com", "password123")))
				.thenThrow(new DuplicateEmailException());
		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Alex\",\"email\":\"alex@example.com\",\"password\":\"password123\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.title").value("Duplicate email"))
				.andExpect(jsonPath("$.status").value(409));
	}
}
