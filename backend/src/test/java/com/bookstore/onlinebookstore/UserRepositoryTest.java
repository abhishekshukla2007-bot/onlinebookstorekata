package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserRepositoryTest {

	@Autowired
	private UserRepository repository;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private PlatformTransactionManager transactionManager;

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

	@Test
	void findsOnlyRequestedUserWithWriteLock() {
		repository.saveAndFlush(new User("Sam Reader", "other-lock@example.com", "sam-password-hash"));
		User user = repository.saveAndFlush(new User("Alex Reader", "lock@example.com", "alex-password-hash"));
		entityManager.clear();

		User found = repository.findByIdForUpdate(user.getId()).orElseThrow();

		assertEquals(user.getId(), found.getId());
		assertEquals(LockModeType.PESSIMISTIC_WRITE, entityManager.getLockMode(found));
		assertTrue(repository.findByIdForUpdate(-1L).isEmpty());
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void serializesConcurrentWriteLocksUntilTransactionCompletes() throws Exception {
		var transaction = new TransactionTemplate(transactionManager);
		Long userId = transaction.execute(status -> repository.saveAndFlush(
				new User("Concurrent Reader", "concurrent-lock@example.com", "password-hash")).getId());

		try (var executor = Executors.newSingleThreadExecutor()) {
			Future<Long> waiting = transaction.execute(status -> {
				repository.findByIdForUpdate(userId).orElseThrow();
				var started = new CountDownLatch(1);
				Future<Long> result = executor.submit(() -> transaction.execute(otherStatus -> {
					started.countDown();
					return repository.findByIdForUpdate(userId).orElseThrow().getId();
				}));
				try {
					assertTrue(started.await(5, TimeUnit.SECONDS));
					assertThrows(TimeoutException.class, () -> result.get(200, TimeUnit.MILLISECONDS));
				}
				catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException(exception);
				}
				return result;
			});

			assertEquals(userId, waiting.get(5, TimeUnit.SECONDS));
		}
		finally {
			transaction.executeWithoutResult(status -> repository.deleteById(userId));
		}
	}
}
