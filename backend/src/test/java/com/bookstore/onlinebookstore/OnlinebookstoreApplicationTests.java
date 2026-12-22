package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import javax.sql.DataSource;

import jakarta.persistence.EntityManagerFactory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@ActiveProfiles("test")
class OnlinebookstoreApplicationTests {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private Environment environment;

	@Test
	void testProfileUsesIsolatedInMemoryDatabase() throws SQLException {
		try (var connection = dataSource.getConnection()) {
			assertEquals("jdbc:h2:mem:onlinebookstore-test", connection.getMetaData().getURL());
			try (var statement = connection.createStatement();
					var results = statement.executeQuery(
							"SELECT COUNT(*) FROM \"flyway_schema_history\" WHERE \"version\" = '2'")) {
				assertTrue(results.next());
				assertEquals(0, results.getInt(1));
			}
		}
	}

	@Test
	void sharedSafeguardsAreConfigured() {
		var properties = entityManagerFactory.getProperties();
		assertEquals("validate", properties.get("hibernate.hbm2ddl.auto"));
		assertEquals("32", String.valueOf(properties.get("hibernate.default_batch_fetch_size")));
		assertEquals("true", String.valueOf(properties.get("hibernate.query.fail_on_pagination_over_collection_fetch")));
		assertEquals("false", environment.getProperty("spring.jpa.open-in-view"));
		assertEquals("health", environment.getProperty("management.endpoints.web.exposure.include"));
		assertEquals("health", environment.getProperty("management.endpoints.jmx.exposure.include"));
		assertEquals("false", environment.getProperty("server.error.include-exception"));
		assertEquals("never", environment.getProperty("server.error.include-message"));
		assertEquals("never", environment.getProperty("server.error.include-binding-errors"));
		assertEquals("never", environment.getProperty("server.error.include-stacktrace"));
	}

}
