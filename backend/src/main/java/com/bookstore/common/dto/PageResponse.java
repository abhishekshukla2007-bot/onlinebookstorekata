package com.bookstore.common.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Paginated response with a zero-based page number.
 */
public record PageResponse<T>(List<T> content, int pageNumber, int pageSize, long totalElements, int totalPages) {

	/**
	 * Creates a response containing the content and metadata of a Spring Data page.
	 *
	 * @param <T> the type of the items in the page
	 * @param page the page to convert
	 * @return the corresponding page response
	 */
	public PageResponse {
		content = List.copyOf(content);
	}

	/**
	 * Creates a response containing the content and metadata of a Spring Data page.
	 *
	 * @param <T> the type of the items in the page
	 * @param page the page to convert
	 * @return the corresponding page response
	 */
	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
				page.getTotalPages());
	}
}
