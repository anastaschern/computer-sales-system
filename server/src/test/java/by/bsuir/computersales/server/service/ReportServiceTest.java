package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.ReportRequestData;
import by.bsuir.computersales.common.dto.ReportRow;
import by.bsuir.computersales.common.dto.ReportType;
import by.bsuir.computersales.common.model.*;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.*;
import by.bsuir.computersales.server.exception.BusinessRuleException;
import by.bsuir.computersales.server.factory.ProductFactory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ReportServiceTest {

    @TempDir
    Path tempDir;

    private FakeSaleDao saleDao;
    private FakeProductDao productDao;
    private FakeApplicationDao applicationDao;

    private ReportService reportService;

    @BeforeEach
    void setUp() throws IOException {
        saleDao = new FakeSaleDao();
        productDao = new FakeProductDao();
        applicationDao = new FakeApplicationDao();

        ServerConfig config = createTestConfig();

        SaleService saleService = new SaleService(saleDao);

        ProductService productService = new ProductService(
                productDao,
                new FakeCategoryDao(),
                new ProductFactory()
        );

        InstallmentService installmentService =
                new InstallmentService(
                        applicationDao,
                        new FakePaymentScheduleDao(),
                        new FakePaymentDao(),
                        saleDao,
                        config
                );

        reportService = new ReportService(
                saleService,
                productService,
                installmentService
        );
    }

    @Test
    void shouldGenerateSalesReportForAdmin() {
        User admin = createUser(1L, RoleType.ADMIN);

        Sale sale = createSale(
                1L,
                10L,
                LocalDate.of(2026, 12, 10),
                2,
                new BigDecimal("100.00")
        );

        Sale oldSale = createSale(
                2L,
                10L,
                LocalDate.of(2026, 11, 30),
                1,
                new BigDecimal("200.00")
        );

        saleDao.allSales = List.of(sale, oldSale);

        List<ReportRow> rows = reportService.generateReport(
                new ReportRequestData(
                        ReportType.SALES_BY_PERIOD,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31)
                ),
                admin
        );

        assertEquals(1, rows.size());
        assertEquals("Продажа №1", rows.get(0).getName());
        assertEquals(2, rows.get(0).getQuantity());
        assertEquals(
                new BigDecimal("200.00"),
                rows.get(0).getAmount()
        );
    }

    @Test
    void shouldGenerateSalesReportOnlyForManagerOwnSales() {
        User manager = createUser(2L, RoleType.SALES_MANAGER);

        Sale ownSale = createSale(
                1L,
                2L,
                LocalDate.of(2026, 12, 10),
                1,
                new BigDecimal("500.00")
        );

        saleDao.managerSales = List.of(ownSale);

        List<ReportRow> rows = reportService.generateReport(
                new ReportRequestData(
                        ReportType.SALES_BY_PERIOD,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31)
                ),
                manager
        );

        assertEquals(1, rows.size());
        assertEquals("Продажа №1", rows.get(0).getName());
        assertEquals(2L, saleDao.requestedUserId);
    }

    @Test
    void shouldRejectSalesReportForInstallmentSpecialist() {
        User specialist = createUser(
                3L,
                RoleType.INSTALLMENT_SPECIALIST
        );

        ReportRequestData request = new ReportRequestData(
                ReportType.SALES_BY_PERIOD,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31)
        );

        assertThrows(
                BusinessRuleException.class,
                () -> reportService.generateReport(request, specialist)
        );
    }

    @Test
    void shouldGenerateProductStockReportForEveryRole() {
        productDao.products = List.of(
                new Laptop(
                        1L,
                        null,
                        "Lenovo",
                        "ThinkPad",
                        "ThinkPad T14",
                        "Test specification",
                        new BigDecimal("2500.00"),
                        5,
                        true
                ),
                new Laptop(
                        2L,
                        null,
                        "HP",
                        "ProBook",
                        "ProBook 450",
                        "Test specification",
                        new BigDecimal("1800.00"),
                        0,
                        false
                )
        );

        for (RoleType roleType : RoleType.values()) {
            User user = createUser(1L, roleType);

            List<ReportRow> rows = reportService.generateReport(
                    new ReportRequestData(
                            ReportType.PRODUCT_STOCK,
                            null,
                            null
                    ),
                    user
            );

            assertEquals(2, rows.size());
            assertEquals("ThinkPad T14", rows.get(0).getName());
            assertEquals(5L, rows.get(0).getQuantity());
            assertEquals(
                    new BigDecimal("12500.00"),
                    rows.get(0).getAmount()
            );


            assertTrue(rows.get(1).getDetails().contains("активен: нет"));
            assertEquals(
                    new BigDecimal("0.00"),
                    rows.get(1).getAmount()
            );
        }
    }

    @Test
    void shouldGenerateInstallmentStatusReportForAdmin() {
        User admin = createUser(1L, RoleType.ADMIN);

        applicationDao.applications = List.of(
                createApplication(1L, InstallmentApplicationStatus.CREATED),
                createApplication(2L, InstallmentApplicationStatus.CREATED),
                createApplication(3L, InstallmentApplicationStatus.APPROVED),
                createApplication(4L, InstallmentApplicationStatus.REJECTED)
        );

        List<ReportRow> rows = reportService.generateReport(
                new ReportRequestData(
                        ReportType.INSTALLMENT_APPLICATIONS_BY_STATUS,
                        null,
                        null
                ),
                admin
        );

        assertEquals(
                InstallmentApplicationStatus.values().length,
                rows.size()
        );

        ReportRow createdRow = findStatusRow(
                rows,
                InstallmentApplicationStatus.CREATED
        );

        ReportRow approvedRow = findStatusRow(
                rows,
                InstallmentApplicationStatus.APPROVED
        );

        ReportRow rejectedRow = findStatusRow(
                rows,
                InstallmentApplicationStatus.REJECTED
        );

        ReportRow completedRow = findStatusRow(
                rows,
                InstallmentApplicationStatus.COMPLETED
        );

        assertEquals(2L, createdRow.getQuantity());
        assertEquals(1L, approvedRow.getQuantity());
        assertEquals(1L, rejectedRow.getQuantity());
        assertEquals(0L, completedRow.getQuantity());
        assertEquals(
                "Создана",
                rows.stream()
                        .filter(row -> "CREATED".equals(row.getName()))
                        .findFirst()
                        .orElseThrow()
                        .getDetails()
        );

        assertEquals(
                "На рассмотрении",
                rows.stream()
                        .filter(row -> "ON_REVIEW".equals(row.getName()))
                        .findFirst()
                        .orElseThrow()
                        .getDetails()
        );

        assertEquals(
                "Одобрена",
                rows.stream()
                        .filter(row -> "APPROVED".equals(row.getName()))
                        .findFirst()
                        .orElseThrow()
                        .getDetails()
        );
    }

    @Test
    void shouldGenerateInstallmentStatusReportForSpecialist() {
        User specialist = createUser(
                3L,
                RoleType.INSTALLMENT_SPECIALIST
        );

        applicationDao.applications = List.of(
                createApplication(
                        1L,
                        InstallmentApplicationStatus.IN_PROGRESS
                )
        );

        List<ReportRow> rows = reportService.generateReport(
                new ReportRequestData(
                        ReportType.INSTALLMENT_APPLICATIONS_BY_STATUS,
                        null,
                        null
                ),
                specialist
        );

        assertEquals(
                InstallmentApplicationStatus.values().length,
                rows.size()
        );

        assertEquals(
                1L,
                findStatusRow(
                        rows,
                        InstallmentApplicationStatus.IN_PROGRESS
                ).getQuantity()
        );
    }

    @Test
    void shouldRejectInstallmentReportForSalesManager() {
        User manager = createUser(2L, RoleType.SALES_MANAGER);

        ReportRequestData request = new ReportRequestData(
                ReportType.INSTALLMENT_APPLICATIONS_BY_STATUS,
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> reportService.generateReport(request, manager)
        );
    }

    @Test
    void shouldRejectNullRequest() {
        User admin = createUser(1L, RoleType.ADMIN);

        assertThrows(
                BusinessRuleException.class,
                () -> reportService.generateReport(null, admin)
        );
    }

    @Test
    void shouldRejectNullUser() {
        ReportRequestData request = new ReportRequestData(
                ReportType.PRODUCT_STOCK,
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> reportService.generateReport(request, null)
        );
    }

    @Test
    void shouldRejectUserWithoutRole() {
        User user = new User(
                1L,
                "test_user",
                null,
                true,
                LocalDateTime.now()
        );

        ReportRequestData request = new ReportRequestData(
                ReportType.PRODUCT_STOCK,
                null,
                null
        );

        assertThrows(
                BusinessRuleException.class,
                () -> reportService.generateReport(request, user)
        );
    }

    private ServerConfig createTestConfig() throws IOException {
        Path configFile = tempDir.resolve("server-test.properties");

        String properties = """
                server.host=127.0.0.1
                server.port=8080
                server.thread-pool-size=2
                server.session-timeout-seconds=300
                database.url=jdbc:postgresql://localhost:5432/test
                database.username=test
                database.password=test
                database.pool-size=2
                rules.term.min=3
                rules.term.max=24
                rules.down_payment.min_percent=10
                rules.financed.max=10000.00
                rules.active.max=2
                """;

        Files.writeString(configFile, properties);

        return ServerConfig.load(configFile);
    }

    private User createUser(Long id, RoleType roleType) {
        Role role = new Role(
                id,
                roleType,
                roleType.name()
        );

        return new User(
                id,
                "user_" + id,
                role,
                true,
                LocalDateTime.now()
        );
    }

    private Sale createSale(
            Long saleId,
            Long userId,
            LocalDate saleDate,
            int quantity,
            BigDecimal unitPrice
    ) {
        User user = createUser(userId, RoleType.SALES_MANAGER);

        Customer customer = new Customer(
                1L,
                "Тестовый покупатель",
                "+375291234567",
                "test@example.com",
                "AB1234567"
        );

        Laptop laptop = new Laptop(
                1L,
                null,
                "Test",
                "Model",
                "Test laptop",
                "Test specification",
                unitPrice,
                10,
                true
        );

        SaleItem item = new SaleItem(
                1,
                laptop,
                quantity,
                unitPrice
        );

        return new Sale(
                saleId,
                customer,
                user,
                saleDate.atStartOfDay(),
                SaleStatus.REGISTERED,
                PaymentType.FULL_PAYMENT,
                List.of(item)
        );
    }

    private InstallmentApplication createApplication(
            Long id,
            InstallmentApplicationStatus status
    ) {
        Sale sale = createSale(
                id,
                2L,
                LocalDate.of(2026, 12, 10),
                1,
                new BigDecimal("1000.00")
        );

        return new InstallmentApplication(
                id,
                sale,
                null,
                LocalDateTime.of(2026, 12, 1, 10, 0),
                null,
                12,
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                status,
                (status == InstallmentApplicationStatus.REJECTED
                        || status == InstallmentApplicationStatus.RETURNED)
                        ? "Тестовая причина отказа или возврата"
                        : null
        );
    }

    private ReportRow findStatusRow(
            List<ReportRow> rows,
            InstallmentApplicationStatus status
    ) {
        return rows.stream()
                .filter(row -> row.getName().equals(status.name()))
                .findFirst()
                .orElseThrow();
    }

    private static class FakeSaleDao implements SaleDao {

        private List<Sale> allSales = new ArrayList<>();
        private List<Sale> managerSales = new ArrayList<>();
        private Long requestedUserId;

        @Override
        public List<Sale> findAll() {
            return allSales;
        }

        @Override
        public Optional<Sale> findById(Long saleId) {
            return allSales.stream()
                    .filter(sale -> sale.getSaleId().equals(saleId))
                    .findFirst();
        }

        @Override
        public List<Sale> findByCustomerId(Long customerId) {
            return allSales;
        }

        @Override
        public List<Sale> findByUserId(Long userId) {
            requestedUserId = userId;
            return managerSales;
        }

        @Override
        public Long createSale(
                Long userId,
                by.bsuir.computersales.common.dto.CreateSaleData data
        ) {
            throw new UnsupportedOperationException();
        }
    }

    private static class FakeProductDao implements ProductDao {

        private List<Product> products = new ArrayList<>();

        @Override
        public List<Product> findAll() {
            return products;
        }

        @Override
        public Optional<Product> findById(Long productId) {
            return products.stream()
                    .filter(product -> product.getProductId().equals(productId))
                    .findFirst();
        }

        @Override
        public List<Product> findAllActive() {
            return products.stream()
                    .filter(Product::isActive)
                    .toList();
        }

        @Override
        public Long create(Product product) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean update(Product product) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean deactivate(Long productId) {
            throw new UnsupportedOperationException();
        }
    }

    private static class FakeCategoryDao implements CategoryDao {

        @Override
        public List<Category> findAll() {
            return List.of();
        }

        @Override
        public Optional<Category> findById(Long categoryId) {
            return Optional.empty();
        }

        @Override
        public Long create(Category category) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean update(Category category) {
            throw new UnsupportedOperationException();
        }
    }

    private static class FakeApplicationDao
            implements InstallmentApplicationDao {

        private List<InstallmentApplication> applications =
                new ArrayList<>();

        @Override
        public List<InstallmentApplication> findAll() {
            return applications;
        }

        @Override
        public Optional<InstallmentApplication> findById(Long applicationId) {
            return applications.stream()
                    .filter(application ->
                            application.getApplicationId().equals(applicationId))
                    .findFirst();
        }

        @Override
        public Optional<InstallmentApplication> findBySaleId(Long saleId) {
            return applications.stream()
                    .filter(application ->
                            application.getSale().getSaleId().equals(saleId))
                    .findFirst();
        }

        @Override
        public List<InstallmentApplication> findByStatus(
                InstallmentApplicationStatus status
        ) {
            return applications.stream()
                    .filter(application -> application.getStatus() == status)
                    .toList();
        }

        @Override
        public List<InstallmentApplication> findByReviewerId(Long reviewerId) {
            return List.of();
        }

        @Override
        public Long create(InstallmentApplication application) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void update(InstallmentApplication application) {
            throw new UnsupportedOperationException();
        }
    }

    private static class FakePaymentDao implements PaymentDao {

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
        public List<Payment> findByApplicationId(Long applicationId) {
            return List.of();
        }

        @Override
        public Long create(Payment payment) {
            throw new UnsupportedOperationException();
        }
    }

    private static class FakePaymentScheduleDao
            implements PaymentScheduleDao {

        @Override
        public List<PaymentScheduleItem> findByApplicationId(
                Long applicationId
        ) {
            return List.of();
        }

        @Override
        public void create(PaymentScheduleItem item) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void createAll(List<PaymentScheduleItem> items) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void deleteByApplicationId(Long applicationId) {
            throw new UnsupportedOperationException();
        }
    }
}
