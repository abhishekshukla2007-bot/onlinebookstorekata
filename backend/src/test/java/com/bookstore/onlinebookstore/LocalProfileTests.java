package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LocalProfileTests {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private MockMvc mockMvc;

	@Test
	void localProfileAllowsReactDevelopmentOrigins() throws Exception {
		for (String origin : new String[] {"http://localhost:3000", "http://localhost:5173"}) {
			mockMvc.perform(options("/api/v1/orders/checkout")
							.header(HttpHeaders.ORIGIN, origin)
							.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
							.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type,idempotency-key"))
					.andExpect(status().isOk())
					.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin));
		}
	}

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
