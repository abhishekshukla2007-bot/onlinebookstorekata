package com.bookstore.catalogue.mapper;

import java.util.Objects;

import com.bookstore.catalogue.dto.BookResponse;
import com.bookstore.catalogue.entity.Book;

public final class BookMapper {

	private BookMapper() {
	}

	public static BookResponse toResponse(Book book) {
		Objects.requireNonNull(book, "book must not be null");
		return new BookResponse(book.getId(), book.getIsbn(), book.getTitle(), book.getAuthor(), book.getPrice(),
				book.getAvailableStock());
	}
}
