package com.bookstore.catalogue.service;

import com.bookstore.catalogue.dto.BookResponse;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.mapper.BookMapper;
import com.bookstore.catalogue.repository.BookRepository;
import com.bookstore.common.dto.PageResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides read-only catalogue lookup and pagination operations.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookService {

	private final BookRepository repository;

	public PageResponse<BookResponse> getBooks(Pageable pageable) {
		return PageResponse.from(repository.findAll(pageable).map(BookMapper::toResponse));
	}

	/**
	 * Retrieves a book by its unique identifier.
	 *
	 * @param id the unique identifier of the book
	 * @return the corresponding book response
	 * @throws BookNotFoundException if no book has the requested identifier
	 */
	public BookResponse getBookById(long id) {
		return BookMapper.toResponse(repository.findById(id).orElseThrow(() -> new BookNotFoundException(id)));
	}
}
