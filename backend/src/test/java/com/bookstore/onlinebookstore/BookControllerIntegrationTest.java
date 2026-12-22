package com.bookstore.onlinebookstore;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.repository.BookRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BookControllerIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BookRepository repository;

	@Test
	void listsAndRetrievesPersistedBooks() throws Exception {
		repository.saveAndFlush(new Book("9780132350884", "Clean Code", "Robert C. Martin",
				new BigDecimal("39.99"), 10));
		Book book = repository.saveAndFlush(new Book("9780134685991", "Effective Java", "Joshua Bloch",
				new BigDecimal("45.99"), 7));

		mockMvc.perform(get("/api/v1/books").param("page", "0").param("size", "1").param("sort", "title,desc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(book.getId()))
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.totalPages").value(2));
		mockMvc.perform(get("/api/v1/books/{id}", book.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.isbn").value("9780134685991"));
	}

	@Test
	void otherEndpointsAndMethodsRequireAuthentication() throws Exception {
		mockMvc.perform(get("/actuator/health")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/books/1/other")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/books").with(csrf())).andExpect(status().isUnauthorized());
	}
}
