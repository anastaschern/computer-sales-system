
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.model.*;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.*;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.BusinessRuleException;
import by.bsuir.computersales.server.exception.ValidationException;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PaymentServiceTest {

    private static DatabaseManager databaseManager;

    private PaymentDao paymentDao;
    private PaymentScheduleDao paymentScheduleDao;
    private InstallmentApplicationDao applicationDao;
    private SaleDao saleDao;
    private PaymentService paymentService;

    private Sale sale;
    private InstallmentApplication application;
    private User operator;

    private Long applicationId;

    private final List<String> referenceNumbers =
            new ArrayList<>();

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
        paymentDao = new PaymentDaoImpl(databaseManager);
        paymentScheduleDao =
                new PaymentScheduleDaoImpl(databaseManager);
        applicationDao =
                new InstallmentApplicationDaoImpl(databaseManager);
        saleDao = new SaleDaoImpl(databaseManager);

        paymentService = new PaymentService(
                paymentDao,
                paymentScheduleDao,
                applicationDao,
                saleDao,
                databaseManager
        );

        sale = saleDao.findById(3L)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Тестовая продажа № 3 не найдена"
                        )
                );

        operator = new User(
                2L,
                "manager_test",
                new Role(
                        2L,
                        RoleType.SALES_MANAGER,
                        "Менеджер по продажам"
                ),
                true,
                LocalDateTime.now()
        );

        application = new InstallmentApplication();
        application.setSale(sale);
        application.setTermMonths(1);
        application.setDownPaymentAmount(
                new BigDecimal("300.00")
        );

        applicationId = applicationDao.create(application);

        application = applicationDao.findById(applicationId)
                .orElseThrow();

        application.setStatus(
                InstallmentApplicationStatus.APPROVED
        );
        application.setReviewer(operator);
        application.setDecisionDate(
                application.getApplicationDate().plusSeconds(1)
        );
        applicationDao.update(application);

        paymentScheduleDao.create(
                new PaymentScheduleItem(
                        application,
                        1,
                        LocalDate.of(2027, 1, 15),
                        new BigDecimal("1200.00")
                )
        );
    }

    @AfterEach
    void cleanUp() {
        try (Connection connection =
                     databaseManager.getConnection()) {

            for (String referenceNumber : referenceNumbers) {
                try (PreparedStatement statement =
                             connection.prepareStatement(
                                     """
                                     DELETE FROM payments
                                     WHERE reference_number = ?
                                     """
                             )) {
                    statement.setString(1, referenceNumber);
                    statement.executeUpdate();
                }
            }

            if (applicationId != null) {
                try (PreparedStatement statement =
                             connection.prepareStatement(
                                     """
                                     DELETE FROM payment_schedule
                                     WHERE application_id = ?
                                     """
                             )) {
                    statement.setLong(1, applicationId);
                    statement.executeUpdate();
                }

                try (PreparedStatement statement =
                             connection.prepareStatement(
                                     """
                                     DELETE FROM installment_applications
                                     WHERE application_id = ?
                                     """
                             )) {
                    statement.setLong(1, applicationId);
                    statement.executeUpdate();
                }
                try (PreparedStatement statement =
                             connection.prepareStatement(
                                     """
                                     UPDATE sales
                                     SET status = 'REGISTERED'
                                     WHERE sale_id = 1
                                     """
                             )) {
                    statement.executeUpdate();
                }
            }

            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 """
                                 UPDATE sales
                                 SET status = 'REGISTERED'
                                 WHERE sale_id = 3
                                 """
                         )) {
                statement.executeUpdate();
            }

        } catch (SQLException exception) {
            throw new RuntimeException(
                    "Не удалось очистить тестовые данные",
                    exception
            );
        } finally {
            referenceNumbers.clear();
            applicationId = null;
        }
    }
    @Test
    void shouldRejectPaymentWithFutureDate() {
        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        payment.setPaymentDate(
                LocalDateTime.now().plusDays(1)
        );

        assertThrows(
                ValidationException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж с будущей датой не должен сохраняться"
        );
    }
    @Test
    void shouldRejectPaymentForDifferentSale() {
        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        Sale anotherSale = saleDao.findById(1L)
                .orElseThrow();

        payment.setSale(anotherSale);

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(anotherSale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж по чужой продаже не должен сохраняться"
        );
    }
    @Test
    void shouldRejectPaymentWithZeroAmount() {
        assertThrows(
                IllegalArgumentException.class,
                () -> createPayment(
                        PaymentPurpose.DOWN_PAYMENT,
                        "0.00",
                        null,
                        null
                ),
                "Платёж с нулевой суммой не должен создаваться"
        );
    }
    @Test
    void shouldRejectPaymentByInstallmentSpecialist() {
        User specialist = new User(
                3L,
                "specialist_test",
                new Role(
                        3L,
                        RoleType.INSTALLMENT_SPECIALIST,
                        "Специалист по рассрочке"
                ),
                true,
                LocalDateTime.now()
        );

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        specialist,
                        applicationId
                ),
                "Специалист по рассрочке не должен регистрировать платежи"
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж специалиста не должен сохраняться"
        );
    }

    @Test
    void shouldRejectPaymentByInactiveOperator() {
        User inactiveManager = new User(
                2L,
                "manager_test",
                new Role(2L, RoleType.SALES_MANAGER, "Менеджер по продажам"),
                false,
                LocalDateTime.now()
        );

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(payment, inactiveManager, applicationId),
                "Неактивный сотрудник не должен регистрировать платежи"
        );

        List<Payment> payments = paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(
                        item -> payment.getReferenceNumber().equals(item.getReferenceNumber())
                ),
                "Платёж неактивного сотрудника не должен сохраняться"
        );
    }

    @Test
    void shouldRejectPaymentWithoutOperator() {
        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                ValidationException.class,
                () -> paymentService.registerPayment(payment, null, applicationId),
                "Платёж без оператора не должен регистрироваться"
        );

        List<Payment> payments = paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(
                        item -> payment.getReferenceNumber().equals(item.getReferenceNumber())
                ),
                "Платёж без оператора не должен сохраняться"
        );
    }

    @Test
    void shouldRegisterDownPayment() {
        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "300.00",
                null,
                null
        );

        Payment result = paymentService.registerPayment(
                payment,
                operator,
                applicationId
        );

        assertNotNull(result.getPaymentId());
        assertNull(result.getApplication());
        assertNull(result.getPaymentNumber());

        InstallmentApplication updated =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.APPROVED,
                updated.getStatus()
        );
    }

    @Test
    void shouldRejectDownPaymentForApplicationOnReview() {
        application.setStatus(
                InstallmentApplicationStatus.ON_REVIEW
        );
        applicationDao.update(application);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж по заявке на рассмотрении не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.ON_REVIEW,
                updatedApplication.getStatus()
        );
    }

    @Test
    void shouldRejectDownPaymentForUnapprovedApplication() {
        application.setStatus(
                InstallmentApplicationStatus.CREATED
        );
        applicationDao.update(application);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Взнос по не одобренной заявке не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.CREATED,
                updatedApplication.getStatus()
        );
    }
    @Test
    void shouldRejectPaymentForCompletedApplication() {
        application.setStatus(
                InstallmentApplicationStatus.COMPLETED
        );
        applicationDao.update(application);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                ),
                "По завершённой заявке нельзя регистрировать платежи"
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж по завершённой заявке не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.COMPLETED,
                updatedApplication.getStatus()
        );
    }
    @Test
    void shouldRejectPaymentForRejectedApplication() {
        application.setStatus(
                InstallmentApplicationStatus.REJECTED
        );
        application.setDecisionReason("Тестовая причина отклонения");
        applicationDao.update(application);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж по отклонённой заявке не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.REJECTED,
                updatedApplication.getStatus()
        );
    }

    @Test
    void shouldRejectPaymentForReturnedApplication() {
        application.setStatus(
                InstallmentApplicationStatus.RETURNED
        );
        application.setDecisionReason("Необходимо исправить данные");
        applicationDao.update(application);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж по возвращённой заявке не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.RETURNED,
                updatedApplication.getStatus()
        );
    }

    @Test
    void shouldRejectSchedulePaymentForUnapprovedApplication() {
        Payment downPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "300.00",
                null,
                null
        );

        paymentService.registerPayment(
                downPayment,
                operator,
                applicationId
        );

        application.setStatus(
                InstallmentApplicationStatus.CREATED
        );
        applicationDao.update(application);

        Payment schedulePayment = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "100.00",
                application,
                1
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        schedulePayment,
                        operator
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        schedulePayment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Платёж по графику не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.CREATED,
                updatedApplication.getStatus()
        );
    }

    @Test
    void shouldSupportPartialDownPaymentAndRejectRepeatedPayment() {
        Payment firstPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        Payment firstResult = paymentService.registerPayment(
                firstPayment,
                operator,
                applicationId
        );

        assertNotNull(firstResult.getPaymentId());

        Payment secondPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "200.00",
                null,
                null
        );

        Payment secondResult = paymentService.registerPayment(
                secondPayment,
                operator,
                applicationId
        );

        assertNotNull(secondResult.getPaymentId());

        Payment repeatedPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "1.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        repeatedPayment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        BigDecimal totalDownPayment = payments.stream()
                .filter(payment ->
                        payment.getPaymentPurpose()
                                == PaymentPurpose.DOWN_PAYMENT
                )
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(
                0,
                totalDownPayment.compareTo(new BigDecimal("300.00"))
        );

        assertTrue(
                payments.stream().noneMatch(payment ->
                        repeatedPayment.getReferenceNumber().equals(
                                payment.getReferenceNumber()
                        )
                )
        );
    }

    @Test
    void shouldSupportPartialSchedulePayment() {
        Payment downPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "300.00",
                null,
                null
        );

        paymentService.registerPayment(
                downPayment,
                operator,
                applicationId
        );

        Payment firstPart = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "500.00",
                application,
                1
        );

        Payment firstResult = paymentService.registerPayment(
                firstPart,
                operator
        );

        assertNotNull(firstResult.getPaymentId());

        InstallmentApplication partiallyPaidApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.IN_PROGRESS,
                partiallyPaidApplication.getStatus()
        );

        BigDecimal paidAmount = paymentDao.findBySaleId(sale.getSaleId())
                .stream()
                .filter(payment ->
                        payment.getPaymentPurpose()
                                == PaymentPurpose.INSTALLMENT_PAYMENT
                )
                .filter(payment ->
                        payment.getPaymentNumber() == 1
                )
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(
                0,
                paidAmount.compareTo(new BigDecimal("500.00"))
        );

        Payment secondPart = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "700.00",
                application,
                1
        );

        Payment secondResult = paymentService.registerPayment(
                secondPart,
                operator
        );

        assertNotNull(secondResult.getPaymentId());

        InstallmentApplication completedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        Sale updatedSale = saleDao.findById(sale.getSaleId())
                .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.COMPLETED,
                completedApplication.getStatus()
        );

        assertEquals(
                SaleStatus.PAID,
                updatedSale.getStatus()
        );
    }

    @Test
    void shouldRejectSchedulePaymentBeforeFullDownPayment() {
        Payment payment = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "100.00",
                application,
                1
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator
                )
        );

        assertTrue(
                paymentDao.findBySaleId(sale.getSaleId())
                        .stream()
                        .noneMatch(item ->
                                payment.getReferenceNumber().equals(
                                        item.getReferenceNumber()
                                )
                        )
        );
    }

    @Test
    void shouldRejectSkippingUnpaidSchedulePayment() {
        Payment downPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "300.00",
                null,
                null
        );

        paymentService.registerPayment(
                downPayment,
                operator,
                applicationId
        );

        paymentScheduleDao.create(
                new PaymentScheduleItem(
                        application,
                        2,
                        LocalDate.of(2027, 2, 15),
                        new BigDecimal("1200.00")
                )
        );

        Payment secondSchedulePayment = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "100.00",
                application,
                2
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        secondSchedulePayment,
                        operator
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(payment ->
                        secondSchedulePayment.getReferenceNumber().equals(
                                payment.getReferenceNumber()
                        )
                ),
                "Платёж № 2 не должен сохраняться до оплаты платежа № 1"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.APPROVED,
                updatedApplication.getStatus()
        );
    }
    @Test
    void shouldRejectScheduleOverpayment() {
        Payment downPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "300.00",
                null,
                null
        );

        paymentService.registerPayment(
                downPayment,
                operator,
                applicationId
        );

        Payment schedulePayment = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "1200.01",
                application,
                1
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        schedulePayment,
                        operator
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        assertTrue(
                payments.stream().noneMatch(payment ->
                        schedulePayment.getReferenceNumber().equals(
                                payment.getReferenceNumber()
                        )
                ),
                "Отклонённый платёж не должен сохраняться"
        );

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        Sale updatedSale = saleDao.findById(sale.getSaleId())
                .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.APPROVED,
                updatedApplication.getStatus()
        );

        assertEquals(
                SaleStatus.REGISTERED,
                updatedSale.getStatus()
        );
    }

    @Test
    void shouldCompleteInstallmentAfterFullSchedulePayment() {
        Payment downPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "300.00",
                null,
                null
        );

        paymentService.registerPayment(
                downPayment,
                operator,
                applicationId
        );

        Payment schedulePayment = createPayment(
                PaymentPurpose.INSTALLMENT_PAYMENT,
                "1200.00",
                application,
                1
        );

        Payment result = paymentService.registerPayment(
                schedulePayment,
                operator
        );

        assertNotNull(result.getPaymentId());

        InstallmentApplication updatedApplication =
                applicationDao.findById(applicationId)
                        .orElseThrow();

        Sale updatedSale = saleDao.findById(sale.getSaleId())
                .orElseThrow();

        assertEquals(
                InstallmentApplicationStatus.COMPLETED,
                updatedApplication.getStatus()
        );

        assertEquals(
                SaleStatus.PAID,
                updatedSale.getStatus()
        );
    }
    @Test
    void shouldRejectDuplicatePaymentReferenceNumber() {
        Payment firstPayment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        Payment firstResult = paymentService.registerPayment(
                firstPayment,
                operator,
                applicationId
        );

        assertNotNull(firstResult.getPaymentId());

        Payment duplicatePayment = new Payment(
                null,
                sale,
                null,
                null,
                LocalDateTime.now(),
                new BigDecimal("100.00"),
                PaymentMethod.CASH,
                PaymentPurpose.DOWN_PAYMENT,
                firstPayment.getReferenceNumber()
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        duplicatePayment,
                        operator,
                        applicationId
                )
        );

        List<Payment> payments =
                paymentDao.findBySaleId(sale.getSaleId());

        long duplicateCount = payments.stream()
                .filter(payment ->
                        firstPayment.getReferenceNumber().equals(
                                payment.getReferenceNumber()
                        )
                )
                .count();

        assertEquals(
                1,
                duplicateCount,
                "Платёж с повторным номером не должен сохраняться"
        );
    }



    @Test
    void shouldRejectPaymentForCompletedSale() throws SQLException {
        setSaleStatus(SaleStatus.COMPLETED);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        assertPaymentNotSaved(payment);
    }

    @Test
    void shouldRejectPaymentForPaidSale() throws SQLException {
        setSaleStatus(SaleStatus.PAID);

        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        assertPaymentNotSaved(payment);
    }

    @Test
    void shouldRejectFullPaymentForInstallmentSale() {
        Payment payment = createPayment(
                PaymentPurpose.FULL_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator
                )
        );

        assertPaymentNotSaved(payment);
    }

    @Test
    void shouldRejectNullPayment() {
        assertThrows(
                ValidationException.class,
                () -> paymentService.registerPayment(
                        null,
                        operator
                )
        );
    }

    @Test
    void shouldRejectPaymentWithExistingId() {
        Payment payment = createPayment(
                PaymentPurpose.DOWN_PAYMENT,
                "100.00",
                null,
                null
        );

        payment.setPaymentId(1L);

        assertThrows(
                ValidationException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator,
                        applicationId
                )
        );

        assertPaymentNotSaved(payment);
    }

    @Test
    void shouldRegisterFullPaymentForOrdinarySale() {
        Sale fullPaymentSale = saleDao.findById(1L)
                .orElseThrow();

        BigDecimal totalAmount = fullPaymentSale.getTotalAmount();

        assertTrue(totalAmount.signum() > 0);
        assertEquals(
                PaymentType.FULL_PAYMENT,
                fullPaymentSale.getPaymentType()
        );
        assertEquals(
                SaleStatus.REGISTERED,
                fullPaymentSale.getStatus()
        );

        Payment payment = createPaymentForSale(
                fullPaymentSale,
                PaymentPurpose.FULL_PAYMENT,
                totalAmount
        );

        Payment result = paymentService.registerPayment(
                payment,
                operator
        );

        assertNotNull(result.getPaymentId());

        Sale updatedSale = saleDao.findById(1L)
                .orElseThrow();

        assertEquals(SaleStatus.PAID, updatedSale.getStatus());
    }

    @Test
    void shouldRejectFullPaymentOverpayment() {
        Sale fullPaymentSale = saleDao.findById(1L)
                .orElseThrow();

        assertEquals(
                PaymentType.FULL_PAYMENT,
                fullPaymentSale.getPaymentType()
        );

        BigDecimal excessiveAmount = fullPaymentSale
                .getTotalAmount()
                .add(new BigDecimal("0.01"));

        Payment payment = createPaymentForSale(
                fullPaymentSale,
                PaymentPurpose.FULL_PAYMENT,
                excessiveAmount
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator
                )
        );

        assertPaymentNotSaved(payment);
    }

    @Test
    void shouldRejectFullPaymentForInstallmentSaleAfterStatusChange()
            throws SQLException {
        setSaleStatus(SaleStatus.PAID);

        Payment payment = createPayment(
                PaymentPurpose.FULL_PAYMENT,
                "100.00",
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> paymentService.registerPayment(
                        payment,
                        operator
                )
        );

        assertPaymentNotSaved(payment);
    }

    private void setSaleStatus(SaleStatus status)
            throws SQLException {
        try (Connection connection =
                     databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(
                             """
                             UPDATE sales
                             SET status = ?
                             WHERE sale_id = 3
                             """
                     )) {

            statement.setString(1, status.name());
            assertEquals(1, statement.executeUpdate());
        }
    }

    private void assertPaymentNotSaved(Payment payment) {
        List<Payment> payments =
                paymentDao.findBySaleId(payment.getSale().getSaleId());

        assertTrue(
                payments.stream().noneMatch(item ->
                        payment.getReferenceNumber().equals(
                                item.getReferenceNumber()
                        )
                ),
                "Отклонённый платёж не должен сохраняться"
        );
    }

    private Payment createPaymentForSale(
            Sale paymentSale,
            PaymentPurpose purpose,
            BigDecimal amount
    ) {
        String referenceNumber =
                "TEST-SERVICE-" + UUID.randomUUID();

        referenceNumbers.add(referenceNumber);

        return new Payment(
                null,
                paymentSale,
                null,
                null,
                LocalDateTime.now(),
                amount,
                PaymentMethod.CASH,
                purpose,
                referenceNumber
        );
    }

    private Payment createPayment(
            PaymentPurpose purpose,
            String amount,
            InstallmentApplication paymentApplication,
            Integer paymentNumber
    ) {
        String referenceNumber =
                "TEST-SERVICE-" + UUID.randomUUID();

        referenceNumbers.add(referenceNumber);

        return new Payment(
                null,
                sale,
                paymentApplication,
                paymentNumber,
                LocalDateTime.now(),
                new BigDecimal(amount),
                PaymentMethod.CASH,
                purpose,
                referenceNumber
        );
    }
}
