package com.bookstore.catalogue.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import com.bookstore.catalogue.dto.BookResponse;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.repository.BookRepository;
import com.bookstore.common.dto.PageResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

	@Mock
	private BookRepository repository;

	@InjectMocks
	private BookService service;

	@Test
	void retrievesMappedPageWithMetadata() {
		Pageable pageable = PageRequest.of(1, 2, Sort.by("title"));
		Book first = book(11L, "9780134685991", "Effective Java", "Joshua Bloch", "45.99", 7);
		Book second = book(12L, "9780132350884", "Clean Code", "Robert C. Martin", "39.99", 10);
		when(repository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(first, second), pageable, 5));

		PageResponse<BookResponse> result = service.getBooks(pageable);

		assertEquals(List.of(
				new BookResponse(11L, "9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7),
				new BookResponse(12L, "9780132350884", "Clean Code", "Robert C. Martin", new BigDecimal("39.99"), 10)),
				result.content());
		assertEquals(1, result.pageNumber());
		assertEquals(2, result.pageSize());
		assertEquals(5, result.totalElements());
		assertEquals(3, result.totalPages());
		verify(repository).findAll(pageable);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void retrievesEmptyPage() {
		Pageable pageable = PageRequest.of(0, 10);
		when(repository.findAll(pageable)).thenReturn(Page.empty(pageable));

		PageResponse<BookResponse> result = service.getBooks(pageable);

		assertEquals(List.of(), result.content());
		assertEquals(0, result.pageNumber());
		assertEquals(10, result.pageSize());
		assertEquals(0, result.totalElements());
		assertEquals(0, result.totalPages());
		verify(repository).findAll(pageable);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void findsAndMapsBookById() {
		Book book = book(11L, "9780134685991", "Effective Java", "Joshua Bloch", "45.99", 7);
		when(repository.findById(11L)).thenReturn(Optional.of(book));

		BookResponse result = service.getBookById(11L);

		assertEquals(new BookResponse(11L, "9780134685991", "Effective Java", "Joshua Bloch",
				new BigDecimal("45.99"), 7), result);
		verify(repository).findById(11L);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void throwsWhenBookIsNotFound() {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		assertThrows(BookNotFoundException.class, () -> service.getBookById(99L));

		verify(repository).findById(99L);
		verifyNoMoreInteractions(repository);
	}

	private Book book(long id, String isbn, String title, String author, String price, int stock) {
		Book book = new Book(isbn, title, author, new BigDecimal(price), stock);
		ReflectionTestUtils.setField(book, "id", id);
		return book;
	}
}
