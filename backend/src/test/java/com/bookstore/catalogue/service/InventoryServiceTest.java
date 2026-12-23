package com.bookstore.catalogue.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.catalogue.repository.BookRepository;
import com.bookstore.common.exception.InvalidRequestException;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

	@Mock
	private BookRepository repository;

	@Mock
	private EntityManager entityManager;

	@InjectMocks
	private InventoryService service;

	@Test
	void locksBooksInAscendingIdOrderAndValidatesStockWithoutDeduction() {
		Book first = book(1L, 3);
		Book second = book(2L, 5);
		Book third = book(3L, 4);
		Map<Long, Integer> quantities = new LinkedHashMap<>();
		quantities.put(3L, 2);
		quantities.put(1L, 3);
		quantities.put(2L, 1);
		when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(first));
		when(repository.findByIdForUpdate(2L)).thenReturn(Optional.of(second));
		when(repository.findByIdForUpdate(3L)).thenReturn(Optional.of(third));

		Map<Long, Book> lockedBooks = service.lockAndValidateStock(quantities);

		assertEquals(Map.of(1L, first, 2L, second, 3L, third), lockedBooks);
		assertEquals(3, first.getAvailableStock());
		assertEquals(5, second.getAvailableStock());
		assertEquals(4, third.getAvailableStock());
		InOrder lockOrder = inOrder(repository, entityManager);
		lockOrder.verify(repository).findByIdForUpdate(1L);
		lockOrder.verify(entityManager).refresh(first);
		lockOrder.verify(repository).findByIdForUpdate(2L);
		lockOrder.verify(entityManager).refresh(second);
		lockOrder.verify(repository).findByIdForUpdate(3L);
		lockOrder.verify(entityManager).refresh(third);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void rejectsInsufficientStockWithoutDeductingAnyStock() {
		Book first = book(1L, 5);
		Book second = book(2L, 1);
		when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(first));
		when(repository.findByIdForUpdate(2L)).thenReturn(Optional.of(second));

		InsufficientStockException exception = assertThrows(InsufficientStockException.class,
				() -> service.lockAndValidateStock(Map.of(1L, 2, 2L, 2)));

		assertEquals("Insufficient stock for book ID: 2", exception.getMessage());
		assertEquals(5, first.getAvailableStock());
		assertEquals(1, second.getAvailableStock());
		InOrder lockOrder = inOrder(repository);
		lockOrder.verify(repository).findByIdForUpdate(1L);
		lockOrder.verify(repository).findByIdForUpdate(2L);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void rejectsMissingBookWithoutDeductingStock() {
		Book first = book(1L, 5);
		when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(first));
		when(repository.findByIdForUpdate(2L)).thenReturn(Optional.empty());

		BookNotFoundException exception = assertThrows(BookNotFoundException.class,
				() -> service.lockAndValidateStock(Map.of(1L, 2, 2L, 1)));

		assertEquals("Book not found for ID: 2", exception.getMessage());
		assertEquals(5, first.getAvailableStock());
		InOrder lockOrder = inOrder(repository);
		lockOrder.verify(repository).findByIdForUpdate(1L);
		lockOrder.verify(repository).findByIdForUpdate(2L);
		verifyNoMoreInteractions(repository);
	}

	@Test
	void deductsRequestedQuantitiesFromLockedBooks() {
		Book first = book(1L, 5);
		Book second = book(2L, 3);

		service.deductStock(Map.of(1L, first, 2L, second), Map.of(1L, 2, 2L, 3));

		assertEquals(3, first.getAvailableStock());
		assertEquals(0, second.getAvailableStock());
		verifyNoInteractions(repository);
	}

	@Test
	void rejectsMissingOrExtraLockedBooksBeforeDeducting() {
		Book first = book(1L, 5);
		Book second = book(2L, 5);
		Map<Long, Integer> quantities = new LinkedHashMap<>();
		quantities.put(1L, 2);
		quantities.put(2L, 1);

		assertThrows(IllegalStateException.class, () -> service.deductStock(Map.of(1L, first), quantities));
		assertThrows(IllegalStateException.class,
				() -> service.deductStock(Map.of(1L, first, 2L, second), Map.of(1L, 2)));
		assertEquals(5, first.getAvailableStock());
		assertEquals(5, second.getAvailableStock());
		verifyNoInteractions(repository);
	}

	@Test
	void rejectsNullOrIncorrectLockedBookBeforeDeducting() {
		Book first = book(1L, 5);
		Book wrongBook = book(3L, 5);
		Map<Long, Book> lockedBooks = new LinkedHashMap<>();
		lockedBooks.put(1L, first);
		lockedBooks.put(2L, null);
		Map<Long, Integer> quantities = new LinkedHashMap<>();
		quantities.put(1L, 2);
		quantities.put(2L, 1);

		assertThrows(IllegalStateException.class, () -> service.deductStock(lockedBooks, quantities));
		lockedBooks.put(2L, wrongBook);
		assertThrows(IllegalStateException.class, () -> service.deductStock(lockedBooks, quantities));
		assertEquals(5, first.getAvailableStock());
		assertEquals(5, wrongBook.getAvailableStock());
		verifyNoInteractions(repository);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(ints = {0, -1})
	void rejectsInvalidQuantitiesDuringValidation(Integer quantity) {
		Book book = book(1L, 5);
		when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
		Map<Long, Integer> quantities = new LinkedHashMap<>();
		quantities.put(1L, quantity);

		assertThrows(InvalidRequestException.class, () -> service.lockAndValidateStock(quantities));

		assertEquals(5, book.getAvailableStock());
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(ints = {0, -1})
	void rejectsInvalidQuantitiesBeforeAnyDeduction(Integer quantity) {
		Book first = book(1L, 5);
		Book second = book(2L, 5);
		Map<Long, Integer> quantities = new LinkedHashMap<>();
		quantities.put(1L, 2);
		quantities.put(2L, quantity);

		assertThrows(InvalidRequestException.class,
				() -> service.deductStock(Map.of(1L, first, 2L, second), quantities));

		assertEquals(5, first.getAvailableStock());
		assertEquals(5, second.getAvailableStock());
		verifyNoInteractions(repository);
	}

	@Test
	void rejectsInsufficientStockBeforeAnyDeduction() {
		Book first = book(1L, 5);
		Book second = book(2L, 1);
		Map<Long, Integer> quantities = new LinkedHashMap<>();
		quantities.put(1L, 2);
		quantities.put(2L, 2);

		assertThrows(InsufficientStockException.class,
				() -> service.deductStock(Map.of(1L, first, 2L, second), quantities));

		assertEquals(5, first.getAvailableStock());
		assertEquals(1, second.getAvailableStock());
		verifyNoInteractions(repository);
	}

	private Book book(long id, int stock) {
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), stock);
		ReflectionTestUtils.setField(book, "id", id);
		return book;
	}
}
