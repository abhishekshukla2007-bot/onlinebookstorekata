package com.bookstore.common.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

	@Test
	void convertsPageWithZeroBasedNumberAndLongTotal() {
		Page<String> page = new PageImpl<>(List.of("third", "fourth"), PageRequest.of(1, 2), 3_000_000_000L);

		PageResponse<String> response = PageResponse.from(page);

		assertEquals(List.of("third", "fourth"), response.content());
		assertEquals(1, response.pageNumber());
		assertEquals(2, response.pageSize());
		assertEquals(3_000_000_000L, response.totalElements());
		assertEquals(1_500_000_000, response.totalPages());
	}

	@Test
	void convertsEmptyPage() {
		PageResponse<String> response = PageResponse.from(Page.empty(PageRequest.of(0, 10)));

		assertEquals(List.of(), response.content());
		assertEquals(0, response.pageNumber());
		assertEquals(10, response.pageSize());
		assertEquals(0, response.totalElements());
		assertEquals(0, response.totalPages());
	}

	@Test
	void copiesContentAndPreventsMutation() {
		List<String> content = new ArrayList<>(List.of("book"));
		PageResponse<String> response = new PageResponse<>(content, 0, 1, 1, 1);
		content.clear();

		assertEquals(List.of("book"), response.content());
		assertThrows(UnsupportedOperationException.class, () -> response.content().add("other"));
	}
}
