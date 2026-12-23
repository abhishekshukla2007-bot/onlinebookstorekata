package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;

import com.bookstore.auth.entity.User;
import com.bookstore.cart.entity.Cart;
import com.bookstore.cart.entity.CartItem;
import com.bookstore.cart.repository.CartRepository;
import com.bookstore.catalogue.entity.Book;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CartPersistenceTest {

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private CartRepository repository;

	@Test
	void findsOnlyTheRequestedUsersCart() {
		User first = new User("First Reader", "first-cart@example.com", "password-hash");
		User second = new User("Second Reader", "second-cart@example.com", "password-hash");
		User withoutCart = new User("Third Reader", "no-cart@example.com", "password-hash");
		entityManager.persist(first);
		entityManager.persist(second);
		entityManager.persist(withoutCart);
		Cart firstCart = repository.saveAndFlush(new Cart(first));
		repository.saveAndFlush(new Cart(second));
		entityManager.clear();

		Cart found = repository.findByUserId(first.getId()).orElseThrow();
		assertEquals(firstCart.getId(), found.getId());
		assertEquals(first.getId(), found.getUser().getId());
		assertTrue(repository.findByUserId(withoutCart.getId()).isEmpty());
	}

	@Test
	void rejectsSecondCartForTheSameUser() {
		User user = new User("Unique Reader", "unique-cart@example.com", "password-hash");
		entityManager.persist(user);
		repository.saveAndFlush(new Cart(user));

		assertThrows(DataIntegrityViolationException.class,
				() -> repository.saveAndFlush(new Cart(user)));
	}

	@Test
	void cascadesItemsLoadsRelationshipsLazilyAndRemovesOrphans() {
		User user = new User("Cart Reader", "cart@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		entityManager.persist(user);
		entityManager.persist(book);
		Cart cart = new Cart(user);
		cart.addItem(book, 2);
		entityManager.persist(cart);
		entityManager.flush();
		Long cartId = cart.getId();
		Long itemId = cart.getItems().getFirst().getId();
		assertNotNull(itemId);
		assertNotNull(cart.getCreatedAt());
		entityManager.clear();

		cart = entityManager.find(Cart.class, cartId);
		assertFalse(Hibernate.isInitialized(cart.getUser()));
		assertFalse(entityManager.getEntityManagerFactory().getPersistenceUnitUtil().isLoaded(cart, "items"));
		CartItem item = cart.getItems().getFirst();
		assertTrue(entityManager.getEntityManagerFactory().getPersistenceUnitUtil().isLoaded(cart, "items"));
		assertFalse(Hibernate.isInitialized(item.getBook()));
		assertEquals(book.getId(), item.getBook().getId());
		assertEquals(cartId, item.getCart().getId());
		assertEquals(2, item.getQuantity());
		entityManager.clear();

		cart = entityManager.find(Cart.class, cartId);
		cart.clear();
		entityManager.flush();
		entityManager.clear();
		assertNull(entityManager.find(CartItem.class, itemId));
		assertTrue(entityManager.find(Cart.class, cartId).getItems().isEmpty());
		assertNotNull(entityManager.find(Book.class, book.getId()));
		assertNotNull(entityManager.find(User.class, user.getId()));
	}

	@Test
	void rejectsDuplicateBookInCartAtDatabaseLevel() {
		User user = new User("Duplicate Item Reader", "duplicate-item@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		entityManager.persist(user);
		entityManager.persist(book);
		Cart cart = new Cart(user);
		entityManager.persist(cart);
		entityManager.persist(new CartItem(cart, book, 1));
		entityManager.flush();

		assertThrows(PersistenceException.class,
				() -> entityManager.createNativeQuery(
						"INSERT INTO cart_items (cart_id, book_id, quantity) VALUES (:cartId, :bookId, 2)")
						.setParameter("cartId", cart.getId())
						.setParameter("bookId", book.getId())
						.executeUpdate());
	}

	@Test
	void rejectsNonPositiveQuantityAtDatabaseLevel() {
		User user = new User("Invalid Quantity Reader", "invalid-quantity@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		entityManager.persist(user);
		entityManager.persist(book);
		Cart cart = new Cart(user);
		entityManager.persist(cart);
		entityManager.flush();

		assertThrows(PersistenceException.class,
				() -> entityManager.createNativeQuery(
						"INSERT INTO cart_items (cart_id, book_id, quantity) VALUES (:cartId, :bookId, 0)")
						.setParameter("cartId", cart.getId())
						.setParameter("bookId", book.getId())
						.executeUpdate());
	}

	@Test
	void persistsDomainItemChangesAndDeletesRemovedItem() {
		User user = new User("Domain Reader", "domain-cart@example.com", "password-hash");
		Book book = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		entityManager.persist(user);
		entityManager.persist(book);
		Cart cart = repository.saveAndFlush(new Cart(user));

		cart.addItem(book, 2);
		repository.saveAndFlush(cart);
		Long cartId = cart.getId();
		Long itemId = cart.getItems().getFirst().getId();
		entityManager.clear();

		cart = entityManager.find(Cart.class, cartId);
		cart.addItem(entityManager.find(Book.class, book.getId()), 3);
		entityManager.flush();
		entityManager.clear();

		cart = entityManager.find(Cart.class, cartId);
		assertEquals(1, cart.getItems().size());
		assertEquals(itemId, cart.getItems().getFirst().getId());
		assertEquals(5, cart.getItems().getFirst().getQuantity());
		cart.updateItem(book.getId(), 1);
		entityManager.flush();
		entityManager.clear();

		cart = entityManager.find(Cart.class, cartId);
		assertEquals(1, cart.getItems().getFirst().getQuantity());
		cart.removeItem(book.getId());
		entityManager.flush();
		entityManager.clear();

		assertNull(entityManager.find(CartItem.class, itemId));
		assertTrue(entityManager.find(Cart.class, cartId).getItems().isEmpty());
	}

	@Test
	void clearDeletesAllItemOrphansWithoutDeletingCartOrBooks() {
		User user = new User("Clear Reader", "clear-cart@example.com", "password-hash");
		Book first = new Book("9780134685991", "Effective Java", "Joshua Bloch", new BigDecimal("45.99"), 7);
		Book second = new Book("9780132350884", "Clean Code", "Robert Martin", new BigDecimal("35.99"), 5);
		entityManager.persist(user);
		entityManager.persist(first);
		entityManager.persist(second);
		Cart cart = new Cart(user);
		cart.addItem(first, 1);
		cart.addItem(second, 2);
		entityManager.persist(cart);
		entityManager.flush();
		Long cartId = cart.getId();
		Long firstItemId = cart.getItems().getFirst().getId();
		Long secondItemId = cart.getItems().getLast().getId();
		entityManager.clear();

		entityManager.find(Cart.class, cartId).clear();
		entityManager.flush();
		entityManager.clear();

		assertNull(entityManager.find(CartItem.class, firstItemId));
		assertNull(entityManager.find(CartItem.class, secondItemId));
		assertTrue(entityManager.find(Cart.class, cartId).isEmpty());
		assertNotNull(entityManager.find(Book.class, first.getId()));
		assertNotNull(entityManager.find(Book.class, second.getId()));
		assertNotNull(entityManager.find(User.class, user.getId()));
	}
}
