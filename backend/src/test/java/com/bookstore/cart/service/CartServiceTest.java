package com.bookstore.cart.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.auth.repository.UserRepository;
import com.bookstore.cart.dto.CartItemRequest;
import com.bookstore.cart.dto.CartItemResponse;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.dto.UpdateCartItemRequest;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.exception.CartItemNotFoundException;
import com.bookstore.cart.repository.CartRepository;
import com.bookstore.catalogue.entity.Book;
import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.catalogue.repository.BookRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

	private static final long USER_ID = 42L;

	@Mock
	private CartRepository cartRepository;

	@Mock
	private BookRepository bookRepository;

	@Mock
	private UserRepository userRepository;

	@InjectMocks
	private CartService service;

	private User user;
	private Cart cart;
	private Book book;
	private Book otherBook;

	@BeforeEach
	void setUp() {
		user = new User("Cart Reader", "cart@example.com", "password-hash");
		ReflectionTestUtils.setField(user, "id", USER_ID);
		cart = new Cart(user);
		book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		otherBook = new Book("9780132350884", "Clean Code", "Robert C. Martin", new BigDecimal("35.99"), 5);
		ReflectionTestUtils.setField(book, "id", 1L);
		ReflectionTestUtils.setField(otherBook, "id", 2L);
	}

	@Test
	void returnsEmptyCartWithoutCreatingOne() {
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

		CartResponse response = service.getCart(USER_ID);

		assertEquals(List.of(), response.items());
		assertEquals(0, BigDecimal.ZERO.compareTo(response.total()));
		verify(cartRepository, never()).save(any(Cart.class));
		verifyNoInteractions(userRepository, bookRepository);
	}

	@Test
	void returnsEmptyExistingCart() {
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));

		CartResponse response = service.getCart(USER_ID);

		assertEquals(List.of(), response.items());
		assertEquals(0, BigDecimal.ZERO.compareTo(response.total()));
		verifyNoInteractions(userRepository, bookRepository);
	}

	@Test
	void returnsItemsWithExactSubtotalsAndTotal() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 3);
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));

		CartResponse response = service.getCart(USER_ID);

		assertEquals(List.of(
				new CartItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2, new BigDecimal("91.98")),
				new CartItemResponse(2L, "Clean Code", new BigDecimal("35.99"), 3, new BigDecimal("107.97"))),
				response.items());
		assertEquals(new BigDecimal("199.95"), response.total());
		verifyNoInteractions(userRepository, bookRepository);
	}

	@Test
	void createsCartForLockedUserAndAddsFirstItem() {
		when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
		when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));
		when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));

		CartResponse response = service.addItem(USER_ID, new CartItemRequest(book.getId(), 2));

		var savedCart = ArgumentCaptor.forClass(Cart.class);
		verify(cartRepository).save(savedCart.capture());
		assertSame(user, savedCart.getValue().getUser());
		assertEquals(1, savedCart.getValue().getItems().size());
		assertEquals(2, savedCart.getValue().getItems().getFirst().getQuantity());
		assertEquals(List.of(
				new CartItemResponse(1L, "Effective Java", new BigDecimal("45.99"), 2, new BigDecimal("91.98"))),
				response.items());
		assertEquals(new BigDecimal("91.98"), response.total());
		assertEquals(7, book.getAvailableStock());
		verifyLockBeforeCartLookup();
	}

	@Test
	void addsItemToExistingCartWithoutChangingOtherItemsOrStock() {
		cart.addItem(otherBook, 1);
		stubLockedCart();
		when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));
		when(cartRepository.save(cart)).thenReturn(cart);

		CartResponse response = service.addItem(USER_ID, new CartItemRequest(book.getId(), 2));

		assertEquals(2, cart.getItems().size());
		assertEquals(1, cart.getItems().getFirst().getQuantity());
		assertEquals(2, cart.getItems().getLast().getQuantity());
		assertEquals(2, response.items().size());
		assertEquals(new BigDecimal("127.97"), response.total());
		assertEquals(7, book.getAvailableStock());
		assertEquals(5, otherBook.getAvailableStock());
		verifyLockBeforeCartLookup();
	}

	@Test
	void addsDuplicateQuantityUpToAvailableStock() {
		cart.addItem(book, 5);
		var existing = cart.getItems().getFirst();
		stubLockedCart();
		when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));
		when(cartRepository.save(cart)).thenReturn(cart);

		CartResponse response = service.addItem(USER_ID, new CartItemRequest(book.getId(), 2));

		assertEquals(List.of(existing), cart.getItems());
		assertEquals(7, existing.getQuantity());
		assertEquals(7, response.items().getFirst().quantity());
		assertEquals(new BigDecimal("321.93"), response.items().getFirst().subtotal());
		assertEquals(new BigDecimal("321.93"), response.total());
		assertEquals(7, book.getAvailableStock());
	}

	@Test
	void rejectsAdditionExceedingStockWithoutChangingCart() {
		cart.addItem(otherBook, 1);
		var originalItems = List.copyOf(cart.getItems());
		stubLockedCart();
		when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));

		assertThrows(InsufficientStockException.class,
				() -> service.addItem(USER_ID, new CartItemRequest(book.getId(), 8)));

		assertEquals(originalItems, cart.getItems());
		assertEquals(1, cart.getItems().getFirst().getQuantity());
		assertEquals(7, book.getAvailableStock());
		verify(cartRepository, never()).save(any(Cart.class));
	}

	@Test
	void checksCombinedDuplicateQuantityAgainstStockBeforeChangingIt() {
		cart.addItem(book, 5);
		var existing = cart.getItems().getFirst();
		stubLockedCart();
		when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));

		assertThrows(InsufficientStockException.class,
				() -> service.addItem(USER_ID, new CartItemRequest(book.getId(), 3)));

		assertEquals(List.of(existing), cart.getItems());
		assertEquals(5, existing.getQuantity());
		assertEquals(7, book.getAvailableStock());
	}

	@Test
	void rejectsAddingMissingBookWithoutChangingCart() {
		cart.addItem(otherBook, 1);
		var originalItems = List.copyOf(cart.getItems());
		when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
		when(bookRepository.findById(book.getId())).thenReturn(Optional.empty());

		assertThrows(BookNotFoundException.class,
				() -> service.addItem(USER_ID, new CartItemRequest(book.getId(), 2)));

		assertEquals(originalItems, cart.getItems());
		assertEquals(1, cart.getItems().getFirst().getQuantity());
		verify(cartRepository, never()).save(any(Cart.class));
		verifyNoInteractions(cartRepository);
	}

	@Test
	void updatesQuantityToAvailableStockWithoutChangingOtherItems() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 1);
		stubLockedCart();

		CartResponse response = service.updateItem(USER_ID, book.getId(), new UpdateCartItemRequest(7));

		assertEquals(7, cart.getItems().getFirst().getQuantity());
		assertEquals(1, cart.getItems().getLast().getQuantity());
		assertEquals(new BigDecimal("321.93"), response.items().getFirst().subtotal());
		assertEquals(new BigDecimal("357.92"), response.total());
		assertEquals(7, book.getAvailableStock());
		verifyLockBeforeCartLookup();
		verifyNoInteractions(bookRepository);
	}

	@Test
	void rejectsUpdateExceedingStockWithoutChangingQuantity() {
		cart.addItem(book, 2);
		stubLockedCart();

		assertThrows(InsufficientStockException.class,
				() -> service.updateItem(USER_ID, book.getId(), new UpdateCartItemRequest(8)));

		assertEquals(2, cart.getItems().getFirst().getQuantity());
		assertEquals(7, book.getAvailableStock());
		verifyNoInteractions(bookRepository);
	}

	@Test
	void rejectsUpdatingMissingCartItemWithoutChangingQuantity() {
		cart.addItem(otherBook, 2);
		stubLockedCart();

		assertThrows(CartItemNotFoundException.class,
				() -> service.updateItem(USER_ID, book.getId(), new UpdateCartItemRequest(3)));

		assertEquals(2, cart.getItems().getFirst().getQuantity());
		assertSame(otherBook, cart.getItems().getFirst().getBook());
		verifyNoInteractions(bookRepository);
	}

	@Test
	void removesOnlyRequestedItemAndRecalculatesTotal() {
		cart.addItem(book, 2);
		cart.addItem(otherBook, 1);
		var remaining = cart.getItems().getLast();
		stubLockedCart();

		CartResponse response = service.removeItem(USER_ID, book.getId());

		assertEquals(List.of(remaining), cart.getItems());
		assertEquals(List.of(
				new CartItemResponse(2L, "Clean Code", new BigDecimal("35.99"), 1, new BigDecimal("35.99"))),
				response.items());
		assertEquals(new BigDecimal("35.99"), response.total());
		assertEquals(7, book.getAvailableStock());
		verifyLockBeforeCartLookup();
		verifyNoInteractions(bookRepository);
	}

	@Test
	void removesLastItemReturningEmptyCart() {
		cart.addItem(book, 2);
		stubLockedCart();

		CartResponse response = service.removeItem(USER_ID, book.getId());

		assertEquals(List.of(), cart.getItems());
		assertEquals(List.of(), response.items());
		assertEquals(0, BigDecimal.ZERO.compareTo(response.total()));
		verifyNoInteractions(bookRepository);
	}

	@Test
	void rejectsRemovingMissingItemWithoutChangingCart() {
		cart.addItem(otherBook, 1);
		var originalItems = List.copyOf(cart.getItems());
		stubLockedCart();

		assertThrows(CartItemNotFoundException.class, () -> service.removeItem(USER_ID, book.getId()));

		assertEquals(originalItems, cart.getItems());
		assertEquals(1, cart.getItems().getFirst().getQuantity());
		verifyNoInteractions(bookRepository);
	}

	@ParameterizedTest
	@ValueSource(strings = {"add", "update", "remove"})
	void rejectsMissingUserBeforeAccessingCartOrBooks(String operation) {
		when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.empty());

		assertThrows(InvalidCredentialsException.class, () -> {
			switch (operation) {
				case "add" -> service.addItem(USER_ID, new CartItemRequest(book.getId(), 1));
				case "update" -> service.updateItem(USER_ID, book.getId(), new UpdateCartItemRequest(1));
				case "remove" -> service.removeItem(USER_ID, book.getId());
				default -> throw new AssertionError("Unexpected operation: " + operation);
			}
		});

		verify(userRepository).findByIdForUpdate(USER_ID);
		verifyNoInteractions(cartRepository, bookRepository);
	}

	@ParameterizedTest
	@ValueSource(strings = {"update", "remove"})
	void rejectsMissingCartWithoutCreatingOne(String operation) {
		when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

		assertThrows(CartItemNotFoundException.class, () -> {
			switch (operation) {
				case "update" -> service.updateItem(USER_ID, book.getId(), new UpdateCartItemRequest(1));
				case "remove" -> service.removeItem(USER_ID, book.getId());
				default -> throw new AssertionError("Unexpected operation: " + operation);
			}
		});

		verifyLockBeforeCartLookup();
		verify(cartRepository, never()).save(any(Cart.class));
		verifyNoInteractions(bookRepository);
	}

	private void stubLockedCart() {
		when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
		when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
	}

	private void verifyLockBeforeCartLookup() {
		var order = inOrder(userRepository, cartRepository);
		order.verify(userRepository).findByIdForUpdate(USER_ID);
		order.verify(cartRepository).findByUserId(USER_ID);
	}
}
