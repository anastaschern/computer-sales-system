
package by.bsuir.computersales.server.testutil;

import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.database.DatabaseManager;
import org.junit.jupiter.api.Assumptions;
import org.opentest4j.TestAbortedException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

public final class DatabaseTestSupport {

    private static final Path CONFIG_PATH =
            Path.of("../server-test.properties");

    private static final String TEST_DATABASE =
            "installment_shop_test";

    private DatabaseTestSupport() {
    }

    public static DatabaseManager createDatabaseManagerOrSkip() {
        Assumptions.assumeTrue(
                Files.isRegularFile(CONFIG_PATH),
                "Интеграционные тесты пропущены: " +
                        "не найден server-test.properties"
        );

        DatabaseManager databaseManager = null;

        try {
            ServerConfig config = ServerConfig.load(CONFIG_PATH);

            databaseManager = new DatabaseManager(config);

            try (Connection connection =
                         databaseManager.getConnection();
                 Statement statement =
                         connection.createStatement();
                 ResultSet resultSet =
                         statement.executeQuery(
                                 "SELECT current_database()"
                         )) {

                if (!resultSet.next()) {
                    throw new TestAbortedException(
                            "Не удалось определить имя тестовой БД"
                    );
                }

                String databaseName = resultSet.getString(1);

                if (!TEST_DATABASE.equals(databaseName)) {
                    throw new TestAbortedException(
                            "Интеграционные тесты пропущены: " +
                                    "ожидалась база " + TEST_DATABASE +
                                    ", получена " + databaseName
                    );
                }

                if (!connection.isValid(5)) {
                    throw new TestAbortedException(
                            "Тестовая база данных недоступна"
                    );
                }
            }

            return databaseManager;

        } catch (TestAbortedException e) {
            closeQuietly(databaseManager);
            throw e;

        } catch (Exception e) {
            closeQuietly(databaseManager);

            throw new TestAbortedException(
                    "Интеграционные тесты пропущены: " +
                            "не удалось подключиться к тестовой БД",
                    e
            );
        }
    }

    private static void closeQuietly(
            DatabaseManager databaseManager
    ) {
        if (databaseManager != null) {
            try {
                databaseManager.close();
            } catch (Exception ignored) {
                // Игнорируем ошибку закрытия при пропуске теста.
            }
        }
    }
}

