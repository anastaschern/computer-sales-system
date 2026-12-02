
package by.bsuir.computersales.server.database;

import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseManagerTest {

    @Test
    void shouldConnectToPostgreSqlDatabase() throws Exception {
        try (DatabaseManager databaseManager =
                     DatabaseTestSupport.createDatabaseManagerOrSkip();
             Connection connection = databaseManager.getConnection()) {

            assertNotNull(connection);
            assertTrue(connection.isValid(5));

            try (Statement statement = connection.createStatement();
                 ResultSet resultSet =
                         statement.executeQuery("SELECT current_database()")) {

                assertTrue(resultSet.next());
                assertEquals(
                        "installment_shop_test",
                        resultSet.getString(1)
                );
            }
        }
    }
}
