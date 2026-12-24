package com.bookstore.catalogue.service;

import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.catalogue.repository.BookRepository;
import com.bookstore.common.exception.InvalidRequestException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(propagation = Propagation.MANDATORY)
public class InventoryService {

	private final BookRepository bookRepository;
	private final EntityManager entityManager;

	public Map<Long, Book> lockAndValidateStock(
		Map<Long, Integer> requestedQuantities) {

		Map<Long, Book> lockedBooks = new LinkedHashMap<>();

		for (Long bookId : requestedQuantities.keySet()
			.stream().sorted().toList()) {

			Book book = bookRepository.findByIdForUpdate(bookId)
				.orElseThrow(() ->
					new BookNotFoundException(bookId));
			entityManager.refresh(book);

			Integer quantity = requestedQuantities.get(bookId);
			validateQuantity(quantity);

			if (!book.hasSufficientStock(quantity)) {
				log.info("Insufficient stock: bookId={}, requested={}, available={}",
					bookId, quantity, book.getAvailableStock());
				throw new InsufficientStockException(bookId);
			}

			lockedBooks.put(bookId, book);
		}

		return lockedBooks;
	}

	public void deductStock(
		Map<Long, Book> lockedBooks,
		Map<Long, Integer> requestedQuantities) {

		if (!lockedBooks.keySet().equals(
			requestedQuantities.keySet())) {
			throw new IllegalStateException(
				"Locked books and requested quantities do not match");
		}

		requestedQuantities.forEach((bookId, quantity) -> {
			Book book = lockedBooks.get(bookId);

			if (book == null || !bookId.equals(book.getId())) {
				throw new IllegalStateException(
					"Invalid locked book: " + bookId);
			}

			validateQuantity(quantity);

			if (!book.hasSufficientStock(quantity)) {
				throw new InsufficientStockException(bookId);
			}
		});

		requestedQuantities.forEach((bookId, quantity) ->
			lockedBooks.get(bookId).deductStock(quantity));
	}

	private void validateQuantity(Integer quantity) {
		if (quantity == null || quantity <= 0) {
			throw new InvalidRequestException(
				"Quantity must be positive");
		}
	}
}
