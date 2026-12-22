package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;
import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserRepositoryTest {

	@Autowired
	private UserRepository repository;

	@Autowired
	private EntityManager entityManager;

	@Test
	void savesUser() {
		User user = repository.saveAndFlush(new User("Alex Reader", "alex@example.com", "alex-password-hash"));
		assertNotNull(user.getId());
		entityManager.clear();

		User stored = repository.findById(user.getId()).orElseThrow();
		assertEquals("Alex Reader", stored.getName());
		assertEquals("alex@example.com", stored.getEmail());
		assertEquals("alex-password-hash", stored.getPasswordHash());
		assertNotNull(stored.getCreatedAt());
	}

	@Test
	void findsUserByEmail() {
		repository.saveAndFlush(new User("Sam Reader", "sam@example.com", "sam-password-hash"));
		User user = repository.saveAndFlush(new User("Alex Reader", "alex@example.com", "alex-password-hash"));
		entityManager.clear();

		User found = repository.findByEmail("alex@example.com").orElseThrow();

		assertEquals(user.getId(), found.getId());
		assertEquals("alex@example.com", found.getEmail());
	}

	@Test
	void rejectsDuplicateEmail() {
		repository.saveAndFlush(new User("Alex Reader", "duplicate@example.com", "alex-password-hash"));
		entityManager.clear();

		assertThrows(DataIntegrityViolationException.class, () -> repository.saveAndFlush(
				new User("Sam Reader", "duplicate@example.com", "sam-password-hash")));
	}
}
