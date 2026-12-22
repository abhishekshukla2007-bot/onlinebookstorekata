package com.bookstore.catalogue.mapper;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class BookMapperTest {

	@Test
	void rejectsNullBook() {
		assertThrows(NullPointerException.class, () -> BookMapper.toResponse(null));
	}
}
