package com.bookstore.cart.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.cart.exception.CartItemNotFoundException;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.common.exception.InvalidRequestException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class CartTest {

	private Cart cart;
	private Book book;
	private Book otherBook;

	@BeforeEach
	void setUp() {
		cart = new Cart(new User("Cart Reader", "cart@example.com", "password-hash"));
		book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		otherBook = new Book("9780132350884", "Clean Code", "Robert C. Martin", new BigDecimal("35.99"), 5);
		ReflectionTestUtils.setField(book, "id", 1L);
		ReflectionTestUtils.setField(otherBook, "id", 2L);
	}

	@Test
	void addsItemWithCartAndBookRelationships() {
		cart.addItem(book, 2);

		assertEquals(1, cart.getItems().size());
		CartItem item = cart.getItems().getFirst();
		assertSame(cart, item.getCart());
		assertSame(book, item.getBook());
		assertEquals(2, item.getQuantity());
	}

	@Test
	void addsDifferentBooksAsSeparateItems() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);

		assertEquals(2, cart.getItems().size());
		assertEquals(2, cart.getItems().stream()
				.filter(item -> item.getBook().getId().equals(book.getId()))
				.findFirst().orElseThrow().getQuantity());
		assertEquals(3, cart.getItems().stream()
				.filter(item -> item.getBook().getId().equals(otherBook.getId()))
				.findFirst().orElseThrow().getQuantity());
	}

	@Test
	void addsDuplicateBookQuantityToExistingItem() {
		cart.addItem(book, 2);
		CartItem existing = cart.getItems().getFirst();
		Book sameBook = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		ReflectionTestUtils.setField(sameBook, "id", book.getId());

		cart.addItem(sameBook, 3);

		assertEquals(List.of(existing), cart.getItems());
		assertEquals(5, existing.getQuantity());
	}

	@Test
	void updatesQuantityWithoutChangingOtherItems() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);
		List<CartItem> originalItems = List.copyOf(cart.getItems());

		cart.updateItem(book.getId(), 1);

		assertEquals(originalItems, cart.getItems());
		assertEquals(1, originalItems.getFirst().getQuantity());
		assertEquals(3, originalItems.getLast().getQuantity());
	}

	@Test
	void removesOnlyRequestedItem() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);
		CartItem remaining = cart.getItems().getLast();

		cart.removeItem(book.getId());

		assertEquals(List.of(remaining), cart.getItems());
		assertEquals(3, remaining.getQuantity());
	}

	@Test
	void removesLastItemLeavingEmptyCart() {
		cart.addItem(book, 1);

		cart.removeItem(book.getId());

		assertEquals(List.of(), cart.getItems());
	}

	@Test
	void clearsAllItemsAndAllowsCartToBeReused() {
		assertTrue(cart.isEmpty());
		cart.clear();
		assertTrue(cart.isEmpty());
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);
		assertFalse(cart.isEmpty());
		List<CartItem> snapshot = cart.getItems();
		assertThrows(UnsupportedOperationException.class, () -> snapshot.clear());

		cart.clear();

		assertTrue(cart.isEmpty());
		assertEquals(List.of(), cart.getItems());
		assertEquals(2, snapshot.size());
		assertEquals(BigDecimal.ZERO, cart.calculateTotal());
		cart.addItem(book, 1);
		assertFalse(cart.isEmpty());
		assertEquals(1, cart.getItems().size());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void rejectsInvalidQuantityForNewBookWithoutChangingCart(int quantity) {
		cart.addItem(otherBook, 3);
		List<CartItem> originalItems = List.copyOf(cart.getItems());

		assertThrows(InvalidRequestException.class, () -> cart.addItem(book, quantity));

		assertEquals(originalItems, cart.getItems());
		assertEquals(3, originalItems.getFirst().getQuantity());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void rejectsInvalidDuplicateQuantityWithoutChangingExistingItem(int quantity) {
		cart.addItem(book, 2);
		CartItem existing = cart.getItems().getFirst();

		assertThrows(InvalidRequestException.class, () -> cart.addItem(book, quantity));

		assertEquals(List.of(existing), cart.getItems());
		assertEquals(2, existing.getQuantity());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void rejectsInvalidUpdateWithoutChangingItems(int quantity) {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);
		List<CartItem> originalItems = List.copyOf(cart.getItems());

		assertThrows(InvalidRequestException.class, () -> cart.updateItem(book.getId(), quantity));

		assertEquals(originalItems, cart.getItems());
		assertEquals(2, originalItems.getFirst().getQuantity());
		assertEquals(3, originalItems.getLast().getQuantity());
	}

	@Test
	void rejectsUpdatingMissingItemWithoutChangingCart() {
		cart.addItem(book, 2);
		CartItem existing = cart.getItems().getFirst();

		assertThrows(CartItemNotFoundException.class, () -> cart.updateItem(otherBook.getId(), 3));

		assertEquals(List.of(existing), cart.getItems());
		assertEquals(2, existing.getQuantity());
	}

	@Test
	void rejectsRemovingMissingItemWithoutChangingCart() {
		cart.addItem(book, 2);
		CartItem existing = cart.getItems().getFirst();

		assertThrows(CartItemNotFoundException.class, () -> cart.removeItem(otherBook.getId()));

		assertEquals(List.of(existing), cart.getItems());
		assertEquals(2, existing.getQuantity());
	}

	@Test
	void rejectsDuplicateQuantityOverflowWithoutChangingItem() {
		ReflectionTestUtils.setField(book, "availableStock", Integer.MAX_VALUE);
		cart.addItem(book, Integer.MAX_VALUE);
		CartItem existing = cart.getItems().getFirst();

		InvalidRequestException exception = assertThrows(InvalidRequestException.class, () -> cart.addItem(book, 1));

		assertEquals("Requested quantity is too large", exception.getMessage());
		assertEquals(List.of(existing), cart.getItems());
		assertEquals(Integer.MAX_VALUE, existing.getQuantity());
	}

	@Test
	void keepsDifferentBookIdentitiesSeparateWhenAddingDuplicates() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);
		cart.addItem(book, 1);

		assertEquals(2, cart.getItems().size());
		assertSame(book, cart.getItems().getFirst().getBook());
		assertEquals(3, cart.getItems().getFirst().getQuantity());
		assertSame(otherBook, cart.getItems().getLast().getBook());
		assertEquals(3, cart.getItems().getLast().getQuantity());
	}
}
