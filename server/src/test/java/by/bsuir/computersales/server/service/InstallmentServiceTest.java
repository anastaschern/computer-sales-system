package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.Laptop;
import by.bsuir.computersales.common.model.Payment;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.ProductType;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.Sale;
import by.bsuir.computersales.common.model.SaleItem;
import by.bsuir.computersales.common.model.SaleStatus;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.InstallmentApplicationDao;
import by.bsuir.computersales.server.dao.PaymentDao;
import by.bsuir.computersales.server.dao.PaymentScheduleDao;
import by.bsuir.computersales.server.dao.SaleDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import by.bsuir.computersales.server.exception.BusinessRuleException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.sql.Connection;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallmentServiceTest {

    @TempDir
    Path tempDir;

    private FakeApplicationDao applicationDao;
    private FakePaymentScheduleDao paymentScheduleDao;
    private FakePaymentDao paymentDao;
    private FakeSaleDao saleDao;
    private ServerConfig config;

    private InstallmentService service;

    @BeforeEach
    void setUp() throws Exception {
        applicationDao = new FakeApplicationDao();
        paymentScheduleDao = new FakePaymentScheduleDao();
        paymentDao = new FakePaymentDao();
        saleDao = new FakeSaleDao();

        Path configFile = tempDir.resolve("test.properties");

        Files.writeString(configFile, """
                server.host=127.0.0.1
                server.port=8080
                server.thread-pool-size=5
                server.session-timeout-seconds=1800
                database.url=jdbc:postgresql://localhost:5432/test
                database.username=test
                database.password=test
                database.pool-size=5
                rules.term.min=3
                rules.term.max=24
                rules.down_payment.min_percent=10
                rules.financed.max=10000
                rules.active.max=2
                """);

        config = ServerConfig.load(configFile);

        service = new InstallmentService(
                applicationDao,
                paymentScheduleDao,
                paymentDao,
                saleDao,
                config
        );
    }

    // R1 — полнота данных заявки

    @Test
    void validateApplicationShouldReturnErrorWhenApplicationIsNull() {
        List<String> errors = service.validateApplication(null);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldReturnErrorWhenCustomerDataIsIncomplete() {
        Customer customer = createCustomer();

        customer.setFullName("");
        customer.setPhone("");
        customer.setDocumentReference("");

        InstallmentApplication application =
                createApplication(
                        createSale(1L, customer, "1000"),
                        1L
                );

        List<String> errors = service.validateApplication(application);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptCompleteApplication() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L
                );

        List<String> errors = service.validateApplication(application);

        assertTrue(errors.isEmpty());
    }

    // R2 — срок рассрочки

    @Test
    void validateApplicationShouldRejectTermBelowMinimum() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L
                );

        application.setTermMonths(2);

        List<String> errors = service.validateApplication(application);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptMinimumTerm() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L
                );

        application.setTermMonths(3);

        List<String> errors = service.validateApplication(application);

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptMaximumTerm() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L
                );

        application.setTermMonths(24);

        List<String> errors = service.validateApplication(application);

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldRejectTermAboveMaximum() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L
                );

        application.setTermMonths(25);

        List<String> errors = service.validateApplication(application);

        assertFalse(errors.isEmpty());
    }

    // R3 — первоначальный взнос

    @Test
    void validateApplicationShouldRejectDownPaymentBelowMinimum() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L,
                        "50"
                );

        List<String> errors = service.validateApplication(application);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptMinimumDownPayment() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "1000"),
                        1L,
                        "100"
                );

        List<String> errors = service.validateApplication(application);

        assertTrue(errors.isEmpty());
    }

    // R4 — максимальная сумма финансирования

    @Test
    void validateApplicationShouldRejectFinancedAmountAboveLimit() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "12000"),
                        1L,
                        "1000"
                );

        List<String> errors = service.validateApplication(application);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptFinancedAmountAtLimit() {
        InstallmentApplication application =
                createApplication(
                        createSale(1L, createCustomer(), "11111.13"),
                        1L,
                        "1111.13"
                );

        List<String> errors = service.validateApplication(application);

        assertTrue(errors.isEmpty());
    }

    // R5 — просроченные платежи по другим рассрочкам

    @Test
    void validateApplicationShouldRejectCustomerWithOverduePayments() {
        Customer customer = createCustomer();

        Sale currentSale = createSale(1L, customer, "1000");
        Sale previousSale = createSale(2L, customer, "1000");

        InstallmentApplication currentApplication =
                createApplication(currentSale, 1L);

        InstallmentApplication previousApplication =
                createApplication(previousSale, 2L);

        previousApplication.setStatus(
                InstallmentApplicationStatus.APPROVED
        );

        applicationDao.add(currentApplication);
        applicationDao.add(previousApplication);

        saleDao.setCustomerSales(
                List.of(currentSale, previousSale)
        );

        PaymentScheduleItem overdueItem =
                new PaymentScheduleItem(
                        previousApplication,
                        1,
                        LocalDate.now().minusDays(1),
                        new BigDecimal("100")
                );

        paymentScheduleDao.add(
                previousApplication.getApplicationId(),
                overdueItem
        );

        paymentDao.setPayments(
                previousApplication.getApplicationId(),
                List.of()
        );

        List<String> errors =
                service.validateApplication(currentApplication);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptCustomerWithoutOverduePayments() {
        Customer customer = createCustomer();

        Sale currentSale = createSale(1L, customer, "1000");
        Sale previousSale = createSale(2L, customer, "1000");

        InstallmentApplication currentApplication =
                createApplication(currentSale, 1L);

        InstallmentApplication previousApplication =
                createApplication(previousSale, 2L);

        previousApplication.setStatus(
                InstallmentApplicationStatus.APPROVED
        );

        applicationDao.add(currentApplication);
        applicationDao.add(previousApplication);

        saleDao.setCustomerSales(
                List.of(currentSale, previousSale)
        );

        PaymentScheduleItem futureItem =
                new PaymentScheduleItem(
                        previousApplication,
                        1,
                        LocalDate.now().plusDays(1),
                        new BigDecimal("100")
                );

        paymentScheduleDao.add(
                previousApplication.getApplicationId(),
                futureItem
        );

        paymentDao.setPayments(
                previousApplication.getApplicationId(),
                List.of()
        );

        List<String> errors =
                service.validateApplication(currentApplication);

        assertTrue(errors.isEmpty());
    }
    // R6 — ограничение количества действующих рассрочек

    @Test
    void validateApplicationShouldRejectWhenActiveInstallmentLimitReached() {
        Customer customer = createCustomer();

        Sale currentSale = createSale(1L, customer, "1000");
        Sale activeSale1 = createSale(2L, customer, "1000");
        Sale activeSale2 = createSale(3L, customer, "1000");

        InstallmentApplication currentApplication =
                createApplication(currentSale, 1L);

        InstallmentApplication activeApplication1 =
                createApplication(activeSale1, 2L);

        InstallmentApplication activeApplication2 =
                createApplication(activeSale2, 3L);

        activeApplication1.setStatus(
                InstallmentApplicationStatus.APPROVED
        );

        activeApplication2.setStatus(
                InstallmentApplicationStatus.IN_PROGRESS
        );

        applicationDao.add(currentApplication);
        applicationDao.add(activeApplication1);
        applicationDao.add(activeApplication2);

        saleDao.setCustomerSales(
                List.of(currentSale, activeSale1, activeSale2)
        );

        List<String> errors =
                service.validateApplication(currentApplication);

        assertFalse(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldAcceptWhenActiveInstallmentLimitNotReached() {
        Customer customer = createCustomer();

        Sale currentSale = createSale(1L, customer, "1000");
        Sale activeSale = createSale(2L, customer, "1000");

        InstallmentApplication currentApplication =
                createApplication(currentSale, 1L);

        InstallmentApplication activeApplication =
                createApplication(activeSale, 2L);

        activeApplication.setStatus(
                InstallmentApplicationStatus.APPROVED
        );

        applicationDao.add(currentApplication);
        applicationDao.add(activeApplication);

        saleDao.setCustomerSales(
                List.of(currentSale, activeSale)
        );

        List<String> errors =
                service.validateApplication(currentApplication);

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldNotCountCurrentApplication() {
        Customer customer = createCustomer();

        Sale currentSale = createSale(1L, customer, "1000");
        Sale otherActiveSale = createSale(2L, customer, "1000");

        InstallmentApplication currentApplication =
                createApplication(currentSale, 1L);

        InstallmentApplication otherApplication =
                createApplication(otherActiveSale, 2L);

        // Текущая заявка уже имеет активный статус.
        currentApplication.setStatus(
                InstallmentApplicationStatus.APPROVED
        );

        otherApplication.setStatus(
                InstallmentApplicationStatus.IN_PROGRESS
        );

        applicationDao.add(currentApplication);
        applicationDao.add(otherApplication);

        saleDao.setCustomerSales(
                List.of(currentSale, otherActiveSale)
        );

        List<String> errors =
                service.validateApplication(currentApplication);

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateApplicationShouldNotCountCompletedInstallments() {
        Customer customer = createCustomer();

        Sale currentSale = createSale(1L, customer, "1000");
        Sale completedSale1 = createSale(2L, customer, "1000");
        Sale completedSale2 = createSale(3L, customer, "1000");

        InstallmentApplication currentApplication =
                createApplication(currentSale, 1L);

        InstallmentApplication completedApplication1 =
                createApplication(completedSale1, 2L);

        InstallmentApplication completedApplication2 =
                createApplication(completedSale2, 3L);

        completedApplication1.setStatus(
                InstallmentApplicationStatus.COMPLETED
        );

        completedApplication2.setStatus(
                InstallmentApplicationStatus.COMPLETED
        );

        applicationDao.add(currentApplication);
        applicationDao.add(completedApplication1);
        applicationDao.add(completedApplication2);

        saleDao.setCustomerSales(
                List.of(
                        currentSale,
                        completedSale1,
                        completedSale2
                )
        );

        List<String> errors =
                service.validateApplication(currentApplication);

        assertTrue(errors.isEmpty());
    }

    @Test
    void approveApplicationShouldRejectRepeatedApproval() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        InstallmentService approvalService =
                InstallmentService.withTransactionExecutor(
                        applicationDao,
                        paymentScheduleDao,
                        paymentDao,
                        saleDao,
                        serviceConfig(),
                        operation -> operation.execute(null)
                );

        User reviewer = createReviewer();

        // Первое утверждение должно пройти успешно.
        List<PaymentScheduleItem> schedule =
                approvalService.approveApplication(1L, reviewer);

        assertEquals(12, schedule.size());
        assertEquals(
                InstallmentApplicationStatus.APPROVED,
                application.getStatus()
        );

        // Повторное утверждение должно быть запрещено.
        assertThrows(
                BusinessRuleException.class,
                () -> approvalService.approveApplication(1L, reviewer)
        );

        // Повторный график не должен появиться.
        assertEquals(
                12,
                paymentScheduleDao.findByApplicationId(1L).size()
        );
    }
    // Утверждение заявки и создание графика платежей

    @Test
    void approveApplicationShouldApproveApplicationAndCreateSchedule() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        InstallmentService approvalService =
                InstallmentService.withTransactionExecutor(
                        applicationDao,
                        paymentScheduleDao,
                        paymentDao,
                        saleDao,
                        serviceConfig(),
                        operation -> operation.execute(null)
                );

        User reviewer = createReviewer();

        List<PaymentScheduleItem> schedule =
                approvalService.approveApplication(1L, reviewer);

        assertEquals(
                InstallmentApplicationStatus.APPROVED,
                application.getStatus()
        );

        assertEquals(reviewer, application.getReviewer());
        assertNotNull(application.getDecisionDate());

        assertEquals(12, schedule.size());
        assertEquals(
                12,
                paymentScheduleDao.findByApplicationId(1L).size()
        );

        assertEquals(
                new BigDecimal("75.00"),
                schedule.get(0).getPlannedAmount()
        );

        assertEquals(
                LocalDate.now().plusMonths(1),
                schedule.get(0).getDueDate()
        );

        assertEquals(
                LocalDate.now().plusMonths(12),
                schedule.get(11).getDueDate()
        );
    }

    @Test
    void approveApplicationShouldRejectSalesManager() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        InstallmentService approvalService =
                InstallmentService.withTransactionExecutor(
                        applicationDao,
                        paymentScheduleDao,
                        paymentDao,
                        saleDao,
                        serviceConfig(),
                        operation -> operation.execute(null)
                );

        assertThrows(
                RuntimeException.class,
                () -> approvalService.approveApplication(
                        1L,
                        createUser()
                )
        );

        assertEquals(
                InstallmentApplicationStatus.CREATED,
                application.getStatus()
        );

        assertTrue(
                paymentScheduleDao.findByApplicationId(1L).isEmpty()
        );
    }

    @Test
    void approveApplicationShouldRejectWhenTransactionExecutorIsMissing() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        assertThrows(
                RuntimeException.class,
                () -> service.approveApplication(
                        1L,
                        createReviewer()
                )
        );
    }

    @Test
    void approveApplicationShouldPropagateTransactionFailure() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        InstallmentService approvalService =
                InstallmentService.withTransactionExecutor(
                        applicationDao,
                        paymentScheduleDao,
                        paymentDao,
                        saleDao,
                        serviceConfig(),
                        operation -> {
                            throw new IllegalStateException(
                                    "Ошибка выполнения транзакции"
                            );
                        }
                );

        assertThrows(
                IllegalStateException.class,
                () -> approvalService.approveApplication(
                        1L,
                        createReviewer()
                )
        );
    }

    // Создание заявки на рассрочку

    @Test
    void createApplicationShouldCreateApplication() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        saleDao.setCustomerSales(List.of(sale));

        Long applicationId = service.createApplication(
                10L,
                12,
                new BigDecimal("100")
        );

        assertEquals(1L, applicationId);

        InstallmentApplication application =
                applicationDao.findById(applicationId).orElseThrow();

        assertEquals(sale, application.getSale());
        assertEquals(12, application.getTermMonths());
        assertEquals(
                new BigDecimal("100"),
                application.getDownPaymentAmount()
        );
        assertEquals(
                InstallmentApplicationStatus.CREATED,
                application.getStatus()
        );
        assertNotNull(application.getApplicationDate());
    }

    @Test
    void createApplicationShouldRejectUnknownSale() {
        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        999L,
                        12,
                        new BigDecimal("100")
                )
        );
    }

    @Test
    void createApplicationShouldRejectFullPaymentSale() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        sale.setPaymentType(PaymentType.FULL_PAYMENT);
        saleDao.setCustomerSales(List.of(sale));

        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        10L,
                        12,
                        new BigDecimal("100")
                )
        );
    }

    @Test
    void createApplicationShouldRejectSaleWithInvalidStatus() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        sale.setStatus(SaleStatus.PAID);
        saleDao.setCustomerSales(List.of(sale));

        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        10L,
                        12,
                        new BigDecimal("100")
                )
        );
    }

    @Test
    void createApplicationShouldRejectTermBelowMinimum() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        saleDao.setCustomerSales(List.of(sale));

        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        10L,
                        2,
                        new BigDecimal("100")
                )
        );
    }

    @Test
    void createApplicationShouldRejectTermAboveMaximum() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        saleDao.setCustomerSales(List.of(sale));

        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        10L,
                        25,
                        new BigDecimal("100")
                )
        );
    }

    @Test
    void createApplicationShouldRejectDownPaymentEqualToSaleAmount() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        saleDao.setCustomerSales(List.of(sale));

        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        10L,
                        12,
                        new BigDecimal("1000")
                )
        );
    }

    @Test
    void createApplicationShouldRejectDuplicateApplication() {
        Sale sale = createSale(
                10L,
                createCustomer(),
                "1000"
        );

        saleDao.setCustomerSales(List.of(sale));

        applicationDao.add(
                createApplication(sale, 50L)
        );

        assertThrows(
                RuntimeException.class,
                () -> service.createApplication(
                        10L,
                        12,
                        new BigDecimal("100")
                )
        );
    }

    // Получение заявок

    @Test
    void findAllApplicationsShouldReturnAllApplications() {
        InstallmentApplication first = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        InstallmentApplication second = createApplication(
                createSale(2L, createCustomer(), "2000"),
                2L
        );

        applicationDao.add(first);
        applicationDao.add(second);

        List<InstallmentApplication> result =
                service.findAllApplications();

        assertEquals(2, result.size());
        assertTrue(result.contains(first));
        assertTrue(result.contains(second));
    }

    @Test
    void findApplicationByIdShouldReturnApplication() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        Optional<InstallmentApplication> result =
                service.findApplicationById(1L);

        assertTrue(result.isPresent());
        assertEquals(application, result.orElseThrow());
    }

    @Test
    void findApplicationByIdShouldReturnEmptyForUnknownId() {
        Optional<InstallmentApplication> result =
                service.findApplicationById(999L);

        assertTrue(result.isEmpty());
    }

    @Test
    void findApplicationByIdShouldRejectInvalidId() {
        assertThrows(
                RuntimeException.class,
                () -> service.findApplicationById(0L)
        );
    }

    // Получение графика платежей

    @Test
    void getPaymentScheduleShouldReturnSchedule() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        PaymentScheduleItem item = new PaymentScheduleItem(
                application,
                1,
                LocalDate.now().plusMonths(1),
                new BigDecimal("75")
        );

        paymentScheduleDao.add(1L, item);

        List<PaymentScheduleItem> result =
                service.getPaymentSchedule(1L);

        assertEquals(1, result.size());
        assertEquals(item, result.get(0));
    }

    @Test
    void getPaymentScheduleShouldReturnEmptyListWhenScheduleIsEmpty() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        List<PaymentScheduleItem> result =
                service.getPaymentSchedule(1L);

        assertTrue(result.isEmpty());
    }

    @Test
    void getPaymentScheduleShouldRejectUnknownApplication() {
        assertThrows(
                RuntimeException.class,
                () -> service.getPaymentSchedule(999L)
        );
    }

    // Рассмотрение заявки

    @Test
    void reviewApplicationShouldRejectApplicationWithReason() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        InstallmentApplication result =
                service.reviewApplication(
                        1L,
                        InstallmentApplicationStatus.REJECTED,
                        "Недостаточный доход клиента",
                        createReviewer()
                );

        assertEquals(
                InstallmentApplicationStatus.REJECTED,
                result.getStatus()
        );

        assertEquals(
                "Недостаточный доход клиента",
                result.getDecisionReason()
        );

        assertNotNull(result.getDecisionDate());
        assertNotNull(result.getReviewer());
    }

    @Test
    void reviewApplicationShouldReturnApplicationWithReason() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        InstallmentApplication result =
                service.reviewApplication(
                        1L,
                        InstallmentApplicationStatus.RETURNED,
                        "Необходимо предоставить дополнительные документы",
                        createReviewer()
                );

        assertEquals(
                InstallmentApplicationStatus.RETURNED,
                result.getStatus()
        );

        assertEquals(
                "Необходимо предоставить дополнительные документы",
                result.getDecisionReason()
        );

        assertNotNull(result.getDecisionDate());
    }

    @Test
    void reviewApplicationShouldRejectDecisionWithoutReason() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        assertThrows(
                RuntimeException.class,
                () -> service.reviewApplication(
                        1L,
                        InstallmentApplicationStatus.REJECTED,
                        " ",
                        createReviewer()
                )
        );
    }

    @Test
    void reviewApplicationShouldRejectSalesManager() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        applicationDao.add(application);

        assertThrows(
                RuntimeException.class,
                () -> service.reviewApplication(
                        1L,
                        InstallmentApplicationStatus.REJECTED,
                        "Причина отказа",
                        createUser()
                )
        );

        assertEquals(
                InstallmentApplicationStatus.CREATED,
                application.getStatus()
        );
    }

    @Test
    void reviewApplicationShouldRejectAlreadyReviewedApplication() {
        InstallmentApplication application = createApplication(
                createSale(1L, createCustomer(), "1000"),
                1L
        );

        application.setDecisionReason("Первоначальный отказ");
        application.setStatus(
                InstallmentApplicationStatus.REJECTED
        );

        applicationDao.add(application);

        assertThrows(
                RuntimeException.class,
                () -> service.reviewApplication(
                        1L,
                        InstallmentApplicationStatus.RETURNED,
                        "Повторное рассмотрение",
                        createReviewer()
                )
        );
    }

    // Вспомогательные методы

    private Customer createCustomer() {
        return new Customer(
                1L,
                "Иванов Иван Иванович",
                "+375291234567",
                "test@example.com",
                "MP1234567"
        );
    }

    private User createUser() {
        Role role = new Role(
                1L,
                RoleType.SALES_MANAGER,
                "Менеджер по продажам"
        );

        return new User(
                1L,
                "test_user",
                role,
                true,
                LocalDateTime.now()
        );
    }

    private User createReviewer() {
        Role role = new Role(
                2L,
                RoleType.ADMIN,
                "Администратор"
        );

        return new User(
                2L,
                "test_admin",
                role,
                true,
                LocalDateTime.now()
        );
    }

    private ServerConfig serviceConfig() {
        return config;
    }
    private Sale createSale(
            Long saleId,
            Customer customer,
            String amount
    ) {
        Category category = new Category(
                1L,
                "Ноутбуки",
                "Категория ноутбуков",
                ProductType.LAPTOP
        );

        Laptop laptop = new Laptop(
                1L,
                category,
                "Lenovo",
                "IdeaPad",
                "Тестовый ноутбук",
                "Тестовая конфигурация",
                new BigDecimal(amount),
                10,
                true
        );

        SaleItem saleItem = new SaleItem(
                1,
                laptop,
                1,
                new BigDecimal(amount)
        );

        return new Sale(
                saleId,
                customer,
                createUser(),
                LocalDateTime.now(),
                SaleStatus.REGISTERED,
                PaymentType.INSTALLMENT,
                List.of(saleItem)
        );
    }

    private InstallmentApplication createApplication(
            Sale sale,
            Long applicationId
    ) {
        return createApplication(sale, applicationId, "100");
    }

    private InstallmentApplication createApplication(
            Sale sale,
            Long applicationId,
            String downPayment
    ) {
        return new InstallmentApplication(
                applicationId,
                sale,
                null,
                LocalDateTime.now(),
                null,
                12,
                new BigDecimal(downPayment),
                BigDecimal.ZERO,
                InstallmentApplicationStatus.CREATED,
                null
        );
    }

    // Fake DAO

    private static class FakeApplicationDao
            implements InstallmentApplicationDao {

        private final List<InstallmentApplication> applications =
                new ArrayList<>();

        private long nextId = 1L;

        void add(InstallmentApplication application) {
            applications.add(application);

            if (application.getApplicationId() != null) {
                nextId = Math.max(
                        nextId,
                        application.getApplicationId() + 1
                );
            }
        }

        @Override
        public List<InstallmentApplication> findAll() {
            return new ArrayList<>(applications);
        }

        @Override
        public Optional<InstallmentApplication> findById(
                Long applicationId
        ) {
            return applications.stream()
                    .filter(application ->
                            application.getApplicationId()
                                    .equals(applicationId))
                    .findFirst();
        }
        @Override
        public void lockById(
                Connection connection,
                Long applicationId
        ) {
            // В тестовой реализации блокировка базы данных не требуется.
        }
        @Override
        public Optional<InstallmentApplication> findBySaleId(
                Long saleId
        ) {
            return applications.stream()
                    .filter(application ->
                            application.getSale().getSaleId()
                                    .equals(saleId))
                    .findFirst();
        }

        @Override
        public List<InstallmentApplication> findByStatus(
                InstallmentApplicationStatus status
        ) {
            return applications.stream()
                    .filter(application ->
                            application.getStatus() == status)
                    .toList();
        }

        @Override
        public List<InstallmentApplication> findByReviewerId(
                Long reviewerId
        ) {
            return applications.stream()
                    .filter(application ->
                            application.getReviewer() != null
                                    && application.getReviewer()
                                    .getUserId()
                                    .equals(reviewerId))
                    .toList();
        }

        @Override
        public Long create(InstallmentApplication application) {
            long id = nextId++;

            application.setApplicationId(id);
            applications.add(application);

            return id;
        }

        @Override
        public void update(InstallmentApplication application) {
            // Объект уже хранится в списке и изменяется по ссылке.
        }
    }

    private static class FakePaymentScheduleDao
            implements PaymentScheduleDao {

        private final Map<Long, List<PaymentScheduleItem>> schedules =
                new HashMap<>();

        void add(
                Long applicationId,
                PaymentScheduleItem item
        ) {
            schedules.computeIfAbsent(
                    applicationId,
                    ignored -> new ArrayList<>()
            ).add(item);
        }

        @Override
        public List<PaymentScheduleItem> findByApplicationId(
                Long applicationId
        ) {
            return schedules.getOrDefault(
                    applicationId,
                    List.of()
            );
        }

        @Override
        public void create(PaymentScheduleItem item) {
            add(
                    item.getApplication().getApplicationId(),
                    item
            );
        }

        @Override
        public void createAll(List<PaymentScheduleItem> items) {
            for (PaymentScheduleItem item : items) {
                create(item);
            }
        }

        @Override
        public void deleteByApplicationId(Long applicationId) {
            schedules.remove(applicationId);
        }
    }

    private static class FakePaymentDao
            implements PaymentDao {

        private final Map<Long, List<Payment>> payments =
                new HashMap<>();

        void setPayments(
                Long applicationId,
                List<Payment> items
        ) {
            payments.put(applicationId, items);
        }

        @Override
        public List<Payment> findAll() {
            return List.of();
        }

        @Override
        public Optional<Payment> findById(Long paymentId) {
            return Optional.empty();
        }

        @Override
        public List<Payment> findBySaleId(Long saleId) {
            return List.of();
        }

        @Override
        public List<Payment> findByApplicationId(
                Long applicationId
        ) {
            return payments.getOrDefault(
                    applicationId,
                    List.of()
            );
        }

        @Override
        public Long create(Payment payment) {
            return payment.getPaymentId();
        }
    }

    private static class FakeSaleDao
            implements SaleDao {

        private List<Sale> customerSales = List.of();

        void setCustomerSales(List<Sale> sales) {
            customerSales = sales;
        }

        @Override
        public List<Sale> findAll() {
            return customerSales;
        }

        @Override
        public Optional<Sale> findById(Long saleId) {
            return customerSales.stream()
                    .filter(sale ->
                            sale.getSaleId().equals(saleId))
                    .findFirst();
        }

        @Override
        public List<Sale> findByCustomerId(Long customerId) {
            return customerSales.stream()
                    .filter(sale ->
                            sale.getCustomer() != null
                                    && sale.getCustomer()
                                    .getCustomerId()
                                    .equals(customerId))
                    .toList();
        }

        @Override
        public List<Sale> findByUserId(Long userId) {
            return List.of();
        }

        @Override
        public Long createSale(
                Long userId,
                CreateSaleData saleData
        ) {
            return null;
        }
    }
}