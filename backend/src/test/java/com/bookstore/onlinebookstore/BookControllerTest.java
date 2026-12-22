package com.bookstore.onlinebookstore;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

import com.bookstore.catalogue.dto.BookResponse;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.catalogue.service.BookService;
import com.bookstore.common.dto.PageResponse;

import org.junit.jupiter.api.BeforeEach;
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

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class BookControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private BookService service;

	private BookResponse book;

	@BeforeEach
	void setUp() {
		book = new BookResponse(11L, "9780134685991", "Effective Java", "Joshua Bloch",
				new BigDecimal("45.99"), 7);
	}

	@Test
	void listsBooksWithPageMetadata() throws Exception {
		Pageable pageable = PageRequest.of(0, 10, Sort.by("id"));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(book), 0, 10, 1, 1));

		mockMvc.perform(get("/api/v1/books"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(11))
				.andExpect(jsonPath("$.content[0].isbn").value("9780134685991"))
				.andExpect(jsonPath("$.content[0].title").value("Effective Java"))
				.andExpect(jsonPath("$.content[0].author").value("Joshua Bloch"))
				.andExpect(jsonPath("$.content[0].price").value(45.99))
				.andExpect(jsonPath("$.content[0].availableStock").value(7))
				.andExpect(jsonPath("$.pageNumber").value(0))
				.andExpect(jsonPath("$.pageSize").value(10))
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.totalPages").value(1));
		verify(service).getBooks(pageable);
	}

	@Test
	void forwardsPaginationAndSorting() throws Exception {
		Pageable pageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "title"));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(book), 1, 2, 5, 3));

		mockMvc.perform(get("/api/v1/books").param("page", "1").param("size", "2").param("sort", "title,desc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(11))
				.andExpect(jsonPath("$.pageNumber").value(1))
				.andExpect(jsonPath("$.pageSize").value(2))
				.andExpect(jsonPath("$.totalElements").value(5))
				.andExpect(jsonPath("$.totalPages").value(3));
		verify(service).getBooks(pageable);
	}

	@ParameterizedTest
	@ValueSource(strings = { "id", "isbn", "title", "author", "price", "availableStock" })
	void acceptsSupportedSortFields(String field) throws Exception {
		Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, field));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0));

		mockMvc.perform(get("/api/v1/books").param("page", "0").param("size", "10").param("sort", field + ",asc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(0));
		verify(service).getBooks(pageable);
	}

	@Test
	void retrievesBookById() throws Exception {
		when(service.getBookById(11L)).thenReturn(book);

		mockMvc.perform(get("/api/v1/books/11"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(11))
				.andExpect(jsonPath("$.isbn").value("9780134685991"))
				.andExpect(jsonPath("$.title").value("Effective Java"))
				.andExpect(jsonPath("$.author").value("Joshua Bloch"))
				.andExpect(jsonPath("$.price").value(45.99))
				.andExpect(jsonPath("$.availableStock").value(7));
		verify(service).getBookById(11L);
	}

	@Test
	void returnsNotFoundForMissingBook() throws Exception {
		when(service.getBookById(99L)).thenThrow(new BookNotFoundException(99L));

		mockMvc.perform(get("/api/v1/books/99"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Book not found"))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.detail").value("The requested book was not found."))
				.andExpect(jsonPath("$.instance").value("/api/v1/books/99"))
				.andExpect(jsonPath("$.exception").doesNotExist())
				.andExpect(jsonPath("$.trace").doesNotExist());
		verify(service).getBookById(99L);
	}

	@Test
	void returnsConflictForInsufficientStockWithoutExceptionDetails() throws Exception {
		when(service.getBookById(99L)).thenThrow(new InsufficientStockException(99L));

		mockMvc.perform(get("/api/v1/books/99"))
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Insufficient stock"))
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").value("The requested quantity is not available."))
				.andExpect(jsonPath("$.exception").doesNotExist())
				.andExpect(jsonPath("$.trace").doesNotExist());
		verify(service).getBookById(99L);
	}

	@ParameterizedTest
	@MethodSource("invalidParameters")
	void rejectsInvalidListingParameters(String name, String value) throws Exception {
		mockMvc.perform(get("/api/v1/books").param(name, value))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Invalid request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("One or more request values are invalid."))
				.andExpect(jsonPath("$.exception").doesNotExist())
				.andExpect(jsonPath("$.trace").doesNotExist());
		verifyNoInteractions(service);
	}

	static Stream<Arguments> invalidParameters() {
		return Stream.of(
				Arguments.of("page", "-1"),
				Arguments.of("page", "abc"),
				Arguments.of("page", "2147483648"),
				Arguments.of("size", "0"),
				Arguments.of("size", "-1"),
				Arguments.of("size", "abc"),
				Arguments.of("size", "101"),
				Arguments.of("sort", "unknown,asc"),
				Arguments.of("sort", ""),
				Arguments.of("sort", "title,"),
				Arguments.of("sort", "title,asc,other"),
				Arguments.of("sort", "title,sideways"));
	}

	@Test
	void rejectsNonNumericBookId() throws Exception {
		mockMvc.perform(get("/api/v1/books/not-a-number"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("One or more request values are invalid."));
		verifyNoInteractions(service);
	}

	@Test
	void repeatedPaginationParametersUseFirstValue() throws Exception {
		Pageable pageable = PageRequest.of(1, 2, Sort.by("id"));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(), 1, 2, 0, 0));

		mockMvc.perform(get("/api/v1/books").param("page", "1", "3").param("size", "2", "5"))
				.andExpect(status().isOk());
		verify(service).getBooks(pageable);
	}

	@Test
	void acceptsSingleSortWithDefaultDirection() throws Exception {
		Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Order.asc("title")));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0));

		mockMvc.perform(get("/api/v1/books").param("sort", "title"))
				.andExpect(status().isOk());
		verify(service).getBooks(pageable);
	}

	@ParameterizedTest
	@MethodSource("repeatedSortParameters")
	void rejectsRepeatedSortParameters(String first, String second) throws Exception {
		mockMvc.perform(get("/api/v1/books").param("sort", first, second))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(service);
	}

	static Stream<Arguments> repeatedSortParameters() {
		return Stream.of(
				Arguments.of("title", "id,DESC"),
				Arguments.of("title", "desc"),
				Arguments.of("title", ""));
	}

	@Test
	void emptyPaginationParametersUseMvcDefaults() throws Exception {
		Pageable pageable = PageRequest.of(0, 10, Sort.by("id"));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0));

		mockMvc.perform(get("/api/v1/books").param("page", "").param("size", ""))
				.andExpect(status().isOk());
		verify(service).getBooks(pageable);
	}

	@Test
	void acceptsMaximumPageSize() throws Exception {
		Pageable pageable = PageRequest.of(0, 100, Sort.by("id"));
		when(service.getBooks(pageable)).thenReturn(new PageResponse<>(List.of(), 0, 100, 0, 0));

		mockMvc.perform(get("/api/v1/books").param("size", "100")).andExpect(status().isOk());
		verify(service).getBooks(pageable);
	}
}
