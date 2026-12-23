package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import javax.sql.DataSource;

import com.bookstore.auth.entity.User;
import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
class UserPersistenceTest {

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private DataSource dataSource;

	@Test
	@Transactional
	void persistsUserWithCreationTimestamp() {
		User user = new User("Alex Reader", "alex@example.com", "example-password-hash");
		entityManager.persist(user);
		entityManager.flush();
		Long id = user.getId();
		assertNotNull(id);
		assertNotNull(user.getCreatedAt());

		entityManager.clear();
		User stored = entityManager.find(User.class, id);
		assertEquals("Alex Reader", stored.getName());
		assertEquals("alex@example.com", stored.getEmail());
		assertEquals("example-password-hash", stored.getPasswordHash());
		assertEquals(user.getCreatedAt(), stored.getCreatedAt());
	}

	@Test
	void databaseRejectsDuplicateEmail() throws SQLException {
		try (var connection = dataSource.getConnection()) {
			connection.setAutoCommit(false);
			try (var statement = connection.createStatement();
					var result = statement.executeQuery(
							"SELECT CONSTRAINT_TYPE FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS "
									+ "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'USERS' "
									+ "AND CONSTRAINT_NAME = 'UK_USERS_EMAIL'")) {
				assertTrue(result.next());
				assertEquals("UNIQUE", result.getString("CONSTRAINT_TYPE"));
			}
			try (var statement = connection.prepareStatement(
					"INSERT INTO users (name, email, password_hash, created_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP)")) {
				statement.setString(1, "Alex Reader");
				statement.setString(2, "duplicate@example.com");
				statement.setString(3, "example-password-hash");
				statement.executeUpdate();
				assertThrows(SQLException.class, statement::executeUpdate);
			}
			finally {
				connection.rollback();
			}
		}
	}
}
