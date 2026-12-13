package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.Laptop;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.ProductType;
import by.bsuir.computersales.server.dao.CategoryDaoImpl;
import by.bsuir.computersales.server.dao.ProductDaoImpl;
import by.bsuir.computersales.server.dao.SaleDao;
import by.bsuir.computersales.server.dao.SaleDaoImpl;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.BusinessRuleException;
import by.bsuir.computersales.server.exception.InsufficientStockException;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Многопоточный тест: одновременная продажа последних единиц товара.
 * Соответствует тесту C-01 из таблицы 3.4 пояснительной записки.
 */
class ConcurrentSaleTest {

    private static DatabaseManager databaseManager;

    @BeforeAll
    static void setUpDatabase() {
        databaseManager = DatabaseTestSupport.createDatabaseManagerOrSkip();
    }

    @AfterAll
    static void closeDatabase() {
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    @Test
    void concurrentSalesShouldNotSellMoreThanStock() throws Exception {
        final int stock = 10;
        final int clients = 25;

        Long productId = createProduct(stock);
        Long customerId = queryLong(
                "SELECT customer_id FROM customers ORDER BY customer_id LIMIT 1");
        Long userId = queryLong(
                "SELECT user_id FROM users WHERE is_active = TRUE "
                        + "ORDER BY user_id LIMIT 1");

        SaleDao saleDao = new SaleDaoImpl(databaseManager);
        List<Long> saleIds = new CopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(clients);

        try {
            CountDownLatch ready = new CountDownLatch(clients);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Throwable>> results = new ArrayList<>();

            for (int i = 0; i < clients; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        Long saleId = saleDao.createSale(
                                userId,
                                new CreateSaleData(
                                        customerId,
                                        PaymentType.FULL_PAYMENT,
                                        List.of(new SaleItemData(productId, 1))
                                )
                        );
                        saleIds.add(saleId);
                        return null;
                    } catch (Throwable exception) {
                        return exception;
                    }
                }));
            }

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            int successes = 0;
            int rejected = 0;

            for (Future<Throwable> result : results) {
                Throwable error = result.get(60, TimeUnit.SECONDS);
                if (error == null) {
                    successes++;
                } else {
                    // Допустимы только отказы из-за нехватки остатка.
                    assertTrue(
                            error instanceof BusinessRuleException
                                    || error instanceof InsufficientStockException,
                            "Неожиданная ошибка: " + error
                    );
                    rejected++;
                }
            }

            assertEquals(stock, successes);
            assertEquals(clients - stock, rejected);
            assertEquals(0L, queryLong(
                    "SELECT stock_quantity FROM products WHERE product_id = "
                            + productId));
            assertEquals((long) stock, queryLong(
                    "SELECT COALESCE(SUM(quantity), 0) FROM sale_items "
                            + "WHERE product_id = " + productId));
        } finally {
            pool.shutdownNow();
            cleanup(saleIds, productId);
        }
    }

    private Long createProduct(int stock) {
        Category category = new CategoryDaoImpl(databaseManager)
                .findAll()
                .stream()
                .filter(c -> c.getProductType() == ProductType.LAPTOP)
                .findFirst()
                .orElseThrow();

        return new ProductDaoImpl(databaseManager).create(new Laptop(
                null,
                category,
                "Concurrent",
                "Model-" + System.nanoTime(),
                "Ноутбук для многопоточного теста",
                "тест",
                new BigDecimal("100.00"),
                stock,
                true
        ));
    }

    private Long queryLong(String sql) {
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void cleanup(List<Long> saleIds, Long productId) {
        try (Connection connection = databaseManager.getConnection()) {
            for (Long saleId : saleIds) {
                execute(connection, "DELETE FROM sale_items WHERE sale_id = ?", saleId);
                execute(connection, "DELETE FROM sales WHERE sale_id = ?", saleId);
            }
            execute(connection, "DELETE FROM products WHERE product_id = ?", productId);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void execute(Connection connection, String sql, Long id)
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }
}