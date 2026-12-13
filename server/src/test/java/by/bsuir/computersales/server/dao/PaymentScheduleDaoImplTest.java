
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.common.model.Sale;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.DataAccessException;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PaymentScheduleDaoImplTest {

    private static DatabaseManager databaseManager;

    private PaymentScheduleDao paymentScheduleDao;
    private InstallmentApplicationDao applicationDao;
    private SaleDao saleDao;

    private Long applicationId;
    private Sale installmentSale;
    private Long otherApplicationId;

    @BeforeAll
    static void setUpDatabase() {
        databaseManager =
                DatabaseTestSupport.createDatabaseManagerOrSkip();
    }

    @AfterAll
    static void closeDatabase() {
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    @BeforeEach
    void setUp() {
        paymentScheduleDao =
                new PaymentScheduleDaoImpl(databaseManager);

        applicationDao =
                new InstallmentApplicationDaoImpl(databaseManager);

        saleDao = new SaleDaoImpl(databaseManager);

        // Находим продажу с оплатой в рассрочку.
        installmentSale = saleDao.findAll().stream()
                .filter(item ->
                        item.getPaymentType() == PaymentType.INSTALLMENT
                )
                .findFirst()
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Тестовая продажа с оплатой в рассрочку не найдена"
                        )
                );

        // Создаём отдельную заявку для текущего теста.
        InstallmentApplication application =
                new InstallmentApplication();

        application.setSale(installmentSale);
        application.setTermMonths(6);

        applicationId = applicationDao.create(application);
    }

    @AfterEach
    void cleanUp() {
        try (Connection connection =
                     databaseManager.getConnection()) {

            if (applicationId != null) {
                deleteApplicationData(connection, applicationId);
            }

            if (otherApplicationId != null) {
                deleteApplicationData(connection, otherApplicationId);
            }

        } catch (SQLException e) {
            throw new RuntimeException(
                    "Не удалось очистить тестовые данные",
                    e
            );
        } finally {
            applicationId = null;
            otherApplicationId = null;
        }
    }

    private void deleteApplicationData(
            Connection connection,
            Long id) throws SQLException {

        try (PreparedStatement statement =
                     connection.prepareStatement(
                             """
                             DELETE FROM payment_schedule
                             WHERE application_id = ?
                             """
                     )) {

            statement.setLong(1, id);
            statement.executeUpdate();
        }

        try (PreparedStatement statement =
                     connection.prepareStatement(
                             """
                             DELETE FROM installment_applications
                             WHERE application_id = ?
                             """
                     )) {

            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    @Test
    void findByApplicationIdShouldReturnEmptyListWhenScheduleDoesNotExist() {
        List<PaymentScheduleItem> result =
                paymentScheduleDao.findByApplicationId(applicationId);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void createShouldSaveScheduleItem() {
        PaymentScheduleItem item = createItem(
                1,
                LocalDate.of(2027, 1, 15),
                "500.00"
        );

        paymentScheduleDao.create(item);

        List<PaymentScheduleItem> result =
                paymentScheduleDao.findByApplicationId(applicationId);

        assertEquals(1, result.size());
        assertEquals(1, result.get(0).getPaymentNumber());
        assertEquals(
                LocalDate.of(2027, 1, 15),
                result.get(0).getDueDate()
        );
        assertEquals(
                0,
                new BigDecimal("500.00")
                        .compareTo(result.get(0).getPlannedAmount())
        );
    }

    @Test
    void createAllShouldSaveAllScheduleItems() {
        List<PaymentScheduleItem> items = List.of(
                createItem(1, LocalDate.of(2027, 1, 15), "500.00"),
                createItem(2, LocalDate.of(2027, 2, 15), "500.00"),
                createItem(3, LocalDate.of(2027, 3, 15), "500.00")
        );

        paymentScheduleDao.createAll(items);

        List<PaymentScheduleItem> result =
                paymentScheduleDao.findByApplicationId(applicationId);

        assertEquals(3, result.size());
        assertEquals(1, result.get(0).getPaymentNumber());
        assertEquals(2, result.get(1).getPaymentNumber());
        assertEquals(3, result.get(2).getPaymentNumber());
    }

    @Test
    void createAllShouldRollbackWhenDuplicatePaymentNumberExists() {
        List<PaymentScheduleItem> items = List.of(
                createItem(1, LocalDate.of(2027, 1, 15), "500.00"),
                createItem(1, LocalDate.of(2027, 2, 15), "500.00")
        );

        assertThrows(
                DataAccessException.class,
                () -> paymentScheduleDao.createAll(items)
        );

        List<PaymentScheduleItem> result =
                paymentScheduleDao.findByApplicationId(applicationId);

        assertTrue(result.isEmpty());
    }

    @Test
    void deleteByApplicationIdShouldDeleteOnlySelectedSchedule() {
        // Создаём вторую заявку для той же продажи.
        InstallmentApplication otherApplication =
                new InstallmentApplication();

        Sale otherSale = findAnotherSaleWithoutApplication();
        otherApplication.setSale(otherSale);
        otherApplication.setTermMonths(6);

        otherApplicationId = applicationDao.create(otherApplication);

        // Создаём расписание для первой заявки.
        paymentScheduleDao.create(
                createItem(
                        1,
                        LocalDate.of(2027, 1, 15),
                        "500.00"
                )
        );

        // Создаём расписание для второй заявки.
        InstallmentApplication savedOtherApplication =
                applicationDao.findById(otherApplicationId)
                        .orElseThrow();

        paymentScheduleDao.create(
                new PaymentScheduleItem(
                        savedOtherApplication,
                        1,
                        LocalDate.of(2027, 1, 15),
                        new BigDecimal("700.00")
                )
        );

        // Удаляем расписание только первой заявки.
        paymentScheduleDao.deleteByApplicationId(applicationId);

        List<PaymentScheduleItem> deletedSchedule =
                paymentScheduleDao.findByApplicationId(applicationId);

        List<PaymentScheduleItem> otherSchedule =
                paymentScheduleDao.findByApplicationId(otherApplicationId);

        assertTrue(deletedSchedule.isEmpty());

        assertEquals(1, otherSchedule.size());
        assertEquals(
                0,
                new BigDecimal("700.00")
                        .compareTo(otherSchedule.get(0).getPlannedAmount())
        );
    }

    @Test
    void findByApplicationIdShouldRejectInvalidId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.findByApplicationId(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.findByApplicationId(0L)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.findByApplicationId(-1L)
        );
    }

    @Test
    void deleteByApplicationIdShouldRejectInvalidId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.deleteByApplicationId(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.deleteByApplicationId(0L)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.deleteByApplicationId(-1L)
        );
    }

    @Test
    void createShouldRejectNullItem() {
        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.create(null)
        );
    }

    @Test
    void createAllShouldRejectNullList() {
        assertThrows(
                IllegalArgumentException.class,
                () -> paymentScheduleDao.createAll(null)
        );
    }

    @Test
    void createAllShouldAcceptEmptyList() {
        assertDoesNotThrow(
                () -> paymentScheduleDao.createAll(List.of())
        );
    }
    private Sale findAnotherSaleWithoutApplication() {
        String sql = """
            SELECT s.sale_id
            FROM sales s
            WHERE s.payment_type = 'INSTALLMENT'
              AND s.sale_id <> ?
              AND NOT EXISTS (
                  SELECT 1
                  FROM installment_applications ia
                  WHERE ia.sale_id = s.sale_id
              )
            ORDER BY s.sale_id
            LIMIT 1
            """;

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, installmentSale.getSaleId());

            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalStateException(
                            "Не найдена другая продажа без заявки на рассрочку"
                    );
                }

                Long saleId = result.getLong("sale_id");

                return saleDao.findById(saleId)
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Продажа для второго расписания не найдена"
                                )
                        );
            }

        } catch (SQLException e) {
            throw new RuntimeException(
                    "Не удалось найти другую продажу для теста",
                    e
            );
        }
    }
    private PaymentScheduleItem createItem(
            int paymentNumber,
            LocalDate dueDate,
            String amount) {

        return new PaymentScheduleItem(
                getApplication(),
                paymentNumber,
                dueDate,
                new BigDecimal(amount)
        );
    }

    private InstallmentApplication getApplication() {
        return applicationDao.findById(applicationId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Тестовая заявка не найдена"
                        )
                );
    }
}
