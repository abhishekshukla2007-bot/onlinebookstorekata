package com.bookstore.onlinebookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class BookSchemaTests {

	@Autowired
	private DataSource dataSource;

	@Test
	void migrationMatchesBookMapping() throws SQLException {
		try (var connection = dataSource.getConnection()) {
			DatabaseMetaData metadata = connection.getMetaData();
			assertColumn(metadata, "ID", Types.BIGINT, 0, 0, true);
			assertColumn(metadata, "ISBN", Types.VARCHAR, 13, 0, false);
			assertColumn(metadata, "TITLE", Types.VARCHAR, 255, 0, false);
			assertColumn(metadata, "AUTHOR", Types.VARCHAR, 255, 0, false);
			assertColumn(metadata, "PRICE", Types.DECIMAL, 12, 2, false);
			assertColumn(metadata, "AVAILABLE_STOCK", Types.INTEGER, 0, 0, false);
			assertColumn(metadata, "CREATED_AT", Types.TIMESTAMP_WITH_TIMEZONE, 0, 6, false);
			assertColumn(metadata, "UPDATED_AT", Types.TIMESTAMP_WITH_TIMEZONE, 0, 6, false);

			try (var keys = metadata.getPrimaryKeys(null, "PUBLIC", "BOOKS")) {
				assertTrue(keys.next());
				assertEquals("ID", keys.getString("COLUMN_NAME"));
				assertFalse(keys.next());
			}
			Map<String, List<String>> uniqueIndexes = new HashMap<>();
			try (var indexes = metadata.getIndexInfo(null, "PUBLIC", "BOOKS", true, false)) {
				while (indexes.next()) {
					String name = indexes.getString("INDEX_NAME");
					if (name != null) {
						uniqueIndexes.computeIfAbsent(name, key -> new ArrayList<>())
								.add(indexes.getString("COLUMN_NAME"));
					}
				}
			}
			assertTrue(uniqueIndexes.containsValue(List.of("ISBN")), "ISBN must have a unique index");
		}
	}

	private void assertColumn(DatabaseMetaData metadata, String name, int type, int size, int scale,
			boolean autoIncrement) throws SQLException {
		try (var columns = metadata.getColumns(null, "PUBLIC", "BOOKS", name)) {
			assertTrue(columns.next(), "Missing column " + name);
			assertEquals(type, columns.getInt("DATA_TYPE"), name);
			assertEquals(DatabaseMetaData.columnNoNulls, columns.getInt("NULLABLE"), name);
			if (size > 0) {
				assertEquals(size, columns.getInt("COLUMN_SIZE"), name);
			}
			assertEquals(scale, columns.getInt("DECIMAL_DIGITS"), name);
			assertEquals(autoIncrement ? "YES" : "NO", columns.getString("IS_AUTOINCREMENT"), name);
			assertFalse(columns.next(), "Duplicate column " + name);
		}
	}
}
