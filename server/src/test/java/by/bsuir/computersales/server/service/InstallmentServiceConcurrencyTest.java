
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.InstallmentApplicationDao;
import by.bsuir.computersales.server.dao.InstallmentApplicationDaoImpl;
import by.bsuir.computersales.server.dao.PaymentDaoImpl;
import by.bsuir.computersales.server.dao.PaymentScheduleDao;
import by.bsuir.computersales.server.dao.PaymentScheduleDaoImpl;
import by.bsuir.computersales.server.dao.SaleDao;
import by.bsuir.computersales.server.dao.SaleDaoImpl;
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
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallmentServiceConcurrencyTest {

    private static final long CUSTOMER_ID = 2L;
    private static final long USER_ID = 2L;
    private static final long PRODUCT_ID = 9L;

    private static DatabaseManager databaseManager;
    private static InstallmentService installmentService;
    private static InstallmentApplicationDao applicationDao;
    private static PaymentScheduleDao paymentScheduleDao;
    private static SaleDao saleDao;

    @BeforeAll
    static void setUp() {
        databaseManager =
                DatabaseTestSupport.createDatabaseManagerOrSkip();

        ServerConfig config =
                ServerConfig.load(Path.of("../server-test.properties"));

        applicationDao =
                new InstallmentApplicationDaoImpl(databaseManager);

        paymentScheduleDao =
                new PaymentScheduleDaoImpl(databaseManager);

        saleDao = new SaleDaoImpl(databaseManager);

        installmentService = new InstallmentService(
                applicationDao,
                paymentScheduleDao,
                new PaymentDaoImpl(databaseManager),
                saleDao,
                config,
                databaseManager
        );
    }

    @AfterAll
    static void tearDown() {
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    @Test
    void shouldApproveApplicationOnlyOnceWhenTwoThreadsRunConcurrently()
            throws Exception {

        int initialStock = getProductStock();

        Long saleId = null;
        Long applicationId = null;

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            saleId = saleDao.createSale(
                    USER_ID,
                    new CreateSaleData(
                            CUSTOMER_ID,
                            PaymentType.INSTALLMENT,
                            List.of(new SaleItemData(PRODUCT_ID, 1))
                    )
            );

            applicationId = installmentService.createApplication(
                    saleId,
                    12,
                    new BigDecimal("20.00")
            );
            final Long testApplicationId = applicationId;
            assertNotNull(applicationId);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            AtomicInteger successes = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();

            User reviewer = createReviewer();

            Runnable approvalTask = () -> {
                ready.countDown();

                try {
                    assertTrue(
                            start.await(10, TimeUnit.SECONDS),
                            "Поток не получил сигнал старта"
                    );

                    installmentService.approveApplication(
                            testApplicationId,
                            reviewer
                    );

                    successes.incrementAndGet();

                } catch (BusinessRuleException exception) {
                    rejected.incrementAndGet();

                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(exception);
                }
            };

            Future<?> first = executor.submit(approvalTask);
            Future<?> second = executor.submit(approvalTask);

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Потоки не подготовились к запуску"
            );

            start.countDown();

            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);

            assertEquals(
                    1,
                    successes.get(),
                    "Ровно один поток должен утвердить заявку"
            );

            assertEquals(
                    1,
                    rejected.get(),
                    "Второй поток должен получить отказ"
            );

            InstallmentApplication savedApplication =
                    applicationDao.findById(applicationId).orElseThrow();

            assertEquals(
                    InstallmentApplicationStatus.APPROVED,
                    savedApplication.getStatus()
            );

            List<PaymentScheduleItem> schedule =
                    paymentScheduleDao.findByApplicationId(applicationId);

            assertEquals(
                    12,
                    schedule.size(),
                    "График должен быть создан только один раз"
            );

        } finally {
            executor.shutdownNow();

            if (applicationId != null) {
                paymentScheduleDao.deleteByApplicationId(applicationId);
                deleteApplication(applicationId);
            }

            if (saleId != null) {
                deleteSale(saleId);
            }

            restoreProductStock(initialStock);
        }
    }

    private static User createReviewer() {
        Role role = new Role(
                3L,
                RoleType.INSTALLMENT_SPECIALIST,
                "Специалист по рассрочке"
        );

        return new User(
                3L,
                "specialist_test",
                role,
                true,
                LocalDateTime.now()
        );
    }

    private static int getProductStock() throws SQLException {
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT stock_quantity FROM products WHERE product_id = ?"
             )) {

            statement.setLong(1, PRODUCT_ID);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("Товар не найден");
                }

                return resultSet.getInt("stock_quantity");
            }
        }
    }

    private static void restoreProductStock(int stock) throws SQLException {
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE products SET stock_quantity = ? WHERE product_id = ?"
             )) {

            statement.setInt(1, stock);
            statement.setLong(2, PRODUCT_ID);
            statement.executeUpdate();
        }
    }

    private static void deleteApplication(Long applicationId)
            throws SQLException {

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM installment_applications WHERE application_id = ?"
             )) {

            statement.setLong(1, applicationId);
            statement.executeUpdate();
        }
    }

    private static void deleteSale(Long saleId) throws SQLException {
        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);

            try {
                try (PreparedStatement items = connection.prepareStatement(
                        "DELETE FROM sale_items WHERE sale_id = ?"
                )) {
                    items.setLong(1, saleId);
                    items.executeUpdate();
                }

                try (PreparedStatement sale = connection.prepareStatement(
                        "DELETE FROM sales WHERE sale_id = ?"
                )) {
                    sale.setLong(1, saleId);
                    sale.executeUpdate();
                }

                connection.commit();

            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }
}
