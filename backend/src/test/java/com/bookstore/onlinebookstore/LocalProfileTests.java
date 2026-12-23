package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@ActiveProfiles("local")
class LocalProfileTests {

	@Autowired
	private DataSource dataSource;

	@Test
	void localProfileUsesInMemoryDatabase() throws SQLException {
		try (var connection = dataSource.getConnection()) {
			assertEquals("jdbc:h2:mem:onlinebookstore-local", connection.getMetaData().getURL());
		}
	}

	@Test
	void localProfileLoadsSampleBooks() throws SQLException {
		try (var connection = dataSource.getConnection();
				var statement = connection.createStatement();
				var results = statement.executeQuery("SELECT COUNT(*) FROM books")) {
			assertTrue(results.next());
			assertEquals(5, results.getInt(1));
		}
		try (var connection = dataSource.getConnection();
				var statement = connection.createStatement();
				var results = statement.executeQuery(
						"SELECT COUNT(*) FROM \"flyway_schema_history\" WHERE \"version\" = '2' AND \"success\" = TRUE")) {
			assertTrue(results.next());
			assertEquals(1, results.getInt(1));
		}
	}

}
