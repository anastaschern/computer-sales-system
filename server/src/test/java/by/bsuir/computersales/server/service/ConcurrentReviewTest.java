package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.Laptop;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.ProductType;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.CategoryDaoImpl;
import by.bsuir.computersales.server.dao.CustomerDaoImpl;
import by.bsuir.computersales.server.dao.InstallmentApplicationDaoImpl;
import by.bsuir.computersales.server.dao.PaymentDaoImpl;
import by.bsuir.computersales.server.dao.PaymentScheduleDaoImpl;
import by.bsuir.computersales.server.dao.ProductDaoImpl;
import by.bsuir.computersales.server.dao.SaleDaoImpl;
import by.bsuir.computersales.server.dao.UserDaoImpl;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.BusinessRuleException;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Многопоточный тест: несколько специалистов одновременно рассматривают
 * одну заявку. Соответствует тесту C-02 из таблицы 3.4 записки.
 */
class ConcurrentReviewTest {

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
    void concurrentReviewShouldApproveApplicationOnlyOnce() throws Exception {
        final int reviewers = 4;
        final int term = 12;

        ServerConfig config = ServerConfig.load(Path.of("../server-test.properties"));
        SaleDaoImpl saleDao = new SaleDaoImpl(databaseManager);

        InstallmentService service = new InstallmentService(
                new InstallmentApplicationDaoImpl(databaseManager),
                new PaymentScheduleDaoImpl(databaseManager),
                new PaymentDaoImpl(databaseManager),
                saleDao,
                config,
                databaseManager
        );

        // Свежие данные: покупатель с полными сведениями, товар, продажа, заявка.
        Long customerId = new CustomerDaoImpl(databaseManager).create(new Customer(
                null, "Многопоточный Тест", "+375291234567",
                "concurrent@example.com", "Паспорт TEST-" + System.nanoTime()));
        Long productId = createProduct();
        Long salesUserId = queryLong(
                "SELECT user_id FROM users WHERE is_active = TRUE ORDER BY user_id LIMIT 1");
        Long saleId = saleDao.createSale(salesUserId, new CreateSaleData(
                customerId, PaymentType.INSTALLMENT,
                List.of(new SaleItemData(productId, 1))));
        Long applicationId = service.createApplication(
                saleId, term, new BigDecimal("200.00"));
        final Long testApplicationId = applicationId;
        User reviewer = new UserDaoImpl(databaseManager).findAll().stream()
                .filter(u -> u.isActive()
                        && u.getRole() != null
                        && u.getRole().getRoleType() == RoleType.INSTALLMENT_SPECIALIST)
                .findFirst()
                .orElseThrow();

        ExecutorService pool = Executors.newFixedThreadPool(reviewers);

        try {
            CountDownLatch ready = new CountDownLatch(reviewers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Throwable>> results = new ArrayList<>();

            for (int i = 0; i < reviewers; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        service.reviewApplication(
                                testApplicationId,
                                InstallmentApplicationStatus.APPROVED,
                                null,
                                reviewer
                        );
                        return null;
                    } catch (Throwable exception) {
                        return exception;
                    }
                }));
            }

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            int successes = 0;
            for (Future<Throwable> result : results) {
                Throwable error = result.get(60, TimeUnit.SECONDS);
                if (error == null) {
                    successes++;
                } else {
                    if (!(error instanceof BusinessRuleException)) {
                        error.printStackTrace();
                        throw new AssertionError("Неожиданная ошибка: " + error, error);
                    }
                }
            }

            assertEquals(1, successes, "Заявку должен рассмотреть ровно один поток");
            assertEquals((long) term, queryLong(
                    "SELECT COUNT(*) FROM payment_schedule WHERE application_id = "
                            + applicationId), "График должен быть создан один раз");
        } finally {
            pool.shutdownNow();
            cleanup(applicationId, saleId, productId, customerId);
        }
    }

    private Long createProduct() {
        Category category = new CategoryDaoImpl(databaseManager).findAll().stream()
                .filter(c -> c.getProductType() == ProductType.LAPTOP)
                .findFirst().orElseThrow();
        return new ProductDaoImpl(databaseManager).create(new Laptop(
                null, category, "Concurrent", "Review-" + System.nanoTime(),
                "Ноутбук для теста рассмотрения", "тест",
                new BigDecimal("1000.00"), 5, true));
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

    private void cleanup(Long applicationId, Long saleId, Long productId, Long customerId) {
        try (Connection connection = databaseManager.getConnection()) {
            execute(connection, "DELETE FROM payment_schedule WHERE application_id = ?", applicationId);
            execute(connection, "DELETE FROM installment_applications WHERE application_id = ?", applicationId);
            execute(connection, "DELETE FROM sale_items WHERE sale_id = ?", saleId);
            execute(connection, "DELETE FROM sales WHERE sale_id = ?", saleId);
            execute(connection, "DELETE FROM products WHERE product_id = ?", productId);
            execute(connection, "DELETE FROM customers WHERE customer_id = ?", customerId);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void execute(Connection connection, String sql, Long id) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }
}