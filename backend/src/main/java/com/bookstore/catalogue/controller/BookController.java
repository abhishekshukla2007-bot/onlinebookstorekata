package com.bookstore.catalogue.controller;

import com.bookstore.catalogue.dto.BookResponse;
import com.bookstore.catalogue.service.BookService;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.InvalidRequestException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

import static com.bookstore.common.constant.PaginationConstants.DEFAULT_PAGE_NUMBER;
import static com.bookstore.common.constant.PaginationConstants.DEFAULT_PAGE_SIZE;
import static com.bookstore.common.constant.PaginationConstants.MAX_PAGE_SIZE;
import static com.bookstore.common.constant.PaginationConstants.MIN_PAGE_NUMBER;
import static com.bookstore.common.constant.PaginationConstants.MIN_PAGE_SIZE;

@RestController
@RequestMapping("/api/v1/books")
@RequiredArgsConstructor
/**
 * Provides public, paginated access to the bookstore catalogue.
 */
public class BookController {

	/**
	 * Allowed fields for sorting the catalogue.
	 */
	private static final Set<String> SORT_FIELDS = Set.of("id", "isbn", "title", "author", "price", "availableStock");

	/**
	 * Service that retrieves catalogue data.
	 */
	private final BookService service;

	/**
	 * Returns a page of books using validated pagination and sorting options.
	 *
	 * @param page zero-based page index
	 * @param size requested page size, from 1 to 100
	 * @param request the HTTP request containing query parameters
	 * @return requested catalogue page and pagination metadata
	 * @throws InvalidRequestException if the sorting field or direction is
	 *         unsupported or malformed
	 */
	@GetMapping
	public PageResponse<BookResponse> getBooks(
			@RequestParam(name = "page", defaultValue = DEFAULT_PAGE_NUMBER) @Min(MIN_PAGE_NUMBER) int page,
			@RequestParam(name = "size", defaultValue = DEFAULT_PAGE_SIZE) @Min(MIN_PAGE_SIZE) @Max(MAX_PAGE_SIZE) int size,
			HttpServletRequest request) {
		String[] values = request.getParameterValues("sort");
		if (values != null && values.length != 1) {
			throw new InvalidRequestException("Only one sort parameter is allowed");
		}
		String sort = values == null ? "id,asc" : values[0];
		return service.getBooks(PageRequest.of(page, size, parseSort(sort)));
	}

	/**
	 * Returns a single book by its unique identifier.
	 *
	 * @param id the unique identifier of the book
	 * @return the corresponding book response
	 * @throws InvalidRequestException if the identifier is not positive
	 */
	@GetMapping("/{id}")
	public BookResponse getBookById(@PathVariable("id") @Positive long id) {
		return service.getBookById(id);
	}

	/**
	 * Parses a sort parameter into a Spring Data Sort object.
	 *
	 * @param value the sort parameter value
	 * @return the corresponding Sort object
	 * @throws InvalidRequestException if the sort field or direction is invalid
	 */
	private static Sort parseSort(String value) {
		String[] parts = value.split(",", -1);
		if (parts.length > 2 || !SORT_FIELDS.contains(parts[0])) {
			throw new InvalidRequestException("Invalid sort field");
		}
		Sort.Direction direction = Sort.Direction.ASC;
		if (parts.length == 2) {
			if ("desc".equalsIgnoreCase(parts[1])) {
				direction = Sort.Direction.DESC;
			}
			else if (!"asc".equalsIgnoreCase(parts[1])) {
				throw new InvalidRequestException("Invalid sort direction");
			}
		}
		return Sort.by(direction, parts[0]);
	}
}
