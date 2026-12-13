
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.common.dto.CreateInstallmentApplicationData;
import by.bsuir.computersales.common.dto.GetPaymentsData;
import by.bsuir.computersales.common.dto.LoginRequestData;
import by.bsuir.computersales.common.dto.LoginResult;
import by.bsuir.computersales.common.dto.RegisterPaymentData;
import by.bsuir.computersales.common.dto.ReviewApplicationData;
import by.bsuir.computersales.common.model.*;
import by.bsuir.computersales.common.protocol.*;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.*;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.security.PasswordHasher;
import by.bsuir.computersales.server.security.SessionManager;
import by.bsuir.computersales.server.service.*;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClientHandlerInstallmentTest {

    private static DatabaseManager databaseManager;

    private static final Long SALE_ID = 4L;
    private static final BigDecimal DOWN_PAYMENT_AMOUNT =
            new BigDecimal("20.00");
    private static final User ADMIN = new User(
            1L,
            "admin_test",
            new Role(1L, RoleType.ADMIN, "Администратор"),
            true,
            LocalDateTime.now()
    );

    private static final User MANAGER = new User(
            2L,
            "manager_test",
            new Role(2L, RoleType.SALES_MANAGER, "Менеджер по продажам"),
            true,
            LocalDateTime.now()
    );
    private static final User SPECIALIST = new User(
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
    private final PasswordHasher passwordHasher = new PasswordHasher();

    private UserDao userDao;
    private SaleDao saleDao;
    private InstallmentApplicationDao applicationDao;
    private PaymentScheduleDao paymentScheduleDao;
    private PaymentDao paymentDao;

    private SaleService saleService;
    private InstallmentService installmentService;
    private PaymentService paymentService;

    private String referenceNumber;
    private Long applicationId;
    private String originalDocumentReference;
    private boolean documentReferenceCaptured;
    @BeforeAll
    static void setUpDatabase() {
        Assumptions.assumeTrue(
                Files.exists(Path.of("../server-test.properties")),
                "Тесты ClientHandlerInstallmentTest требуют файл server-test.properties"
        );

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
    void setUp() throws Exception {
        ServerConfig config =
                ServerConfig.load(Path.of("../server-test.properties"));

        saleDao = new SaleDaoImpl(databaseManager);
        applicationDao =
                new InstallmentApplicationDaoImpl(databaseManager);
        paymentScheduleDao =
                new PaymentScheduleDaoImpl(databaseManager);
        paymentDao = new PaymentDaoImpl(databaseManager);

        userDao = createUserDao();

        saleService = new SaleService(saleDao);

        installmentService = new InstallmentService(
                applicationDao,
                paymentScheduleDao,
                paymentDao,
                saleDao,
                config,
                databaseManager
        );

        paymentService = new PaymentService(
                paymentDao,
                paymentScheduleDao,
                applicationDao,
                saleDao,
                databaseManager
        );

        Sale sale = saleDao.findById(SALE_ID)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Тестовая продажа № 4 не найдена"
                        )
                );

        assertEquals(PaymentType.INSTALLMENT, sale.getPaymentType());
        assertEquals(SaleStatus.REGISTERED, sale.getStatus());
        prepareCustomerDocumentReference();
    }
    private void prepareCustomerDocumentReference() throws Exception {
        try (Connection connection = databaseManager.getConnection()) {

            try (PreparedStatement statement = connection.prepareStatement(
                    """
                    SELECT c.document_reference
                    FROM customers c
                    JOIN sales s ON s.customer_id = c.customer_id
                    WHERE s.sale_id = ?
                    """
            )) {
                statement.setLong(1, SALE_ID);

                try (var resultSet = statement.executeQuery()) {
                    if (!resultSet.next()) {
                        throw new IllegalStateException(
                                "Покупатель тестовой продажи не найден"
                        );
                    }

                    originalDocumentReference =
                            resultSet.getString("document_reference");

                    documentReferenceCaptured = true;
                }
            }

            try (PreparedStatement statement = connection.prepareStatement(
                    """
                    UPDATE customers
                    SET document_reference = ?
                    WHERE customer_id = (
                        SELECT customer_id
                        FROM sales
                        WHERE sale_id = ?
                    )
                    """
            )) {
                statement.setString(1, "TEST-DOCUMENT-4");
                statement.setLong(2, SALE_ID);
                statement.executeUpdate();
            }
        }
    }
    private void restoreCustomerDocumentReference(
            Connection connection
    ) throws Exception {

        if (!documentReferenceCaptured) {
            return;
        }

        try (PreparedStatement statement = connection.prepareStatement(
                """
                UPDATE customers
                SET document_reference = ?
                WHERE customer_id = (
                    SELECT customer_id
                    FROM sales
                    WHERE sale_id = ?
                )
                """
        )) {
            if (originalDocumentReference == null) {
                statement.setNull(1, java.sql.Types.VARCHAR);
            } else {
                statement.setString(1, originalDocumentReference);
            }

            statement.setLong(2, SALE_ID);
            statement.executeUpdate();
        }

        documentReferenceCaptured = false;
        originalDocumentReference = null;
    }
    @AfterEach
    void cleanUp() throws Exception {
        if (databaseManager == null) {
            return;
        }

        try (Connection connection = databaseManager.getConnection()) {
            restoreCustomerDocumentReference(connection);

            if (referenceNumber != null) {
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
            }

            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 """
                                 UPDATE sales
                                 SET status = 'REGISTERED'
                                 WHERE sale_id = ?
                                 """
                         )) {
                statement.setLong(1, SALE_ID);
                statement.executeUpdate();
            }
        }
    }

    @Test
    void shouldProcessInstallmentWorkflowThroughNetwork()
            throws Exception {

        referenceNumber = "NETWORK-TEST-" + UUID.randomUUID();

        try (TestConnection connection = openConnection()) {

            // 1. Авторизация менеджера.
            String managerToken =
                    connection.login("manager_test");

            // Проверка доступа менеджера к списку продаж.
            Response managerSalesResponse = connection.send(
                    new Request(
                            RequestType.GET_SALES,
                            managerToken,
                            null
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    managerSalesResponse.getStatus()
            );

            assertInstanceOf(List.class, managerSalesResponse.getPayload());

            List<?> managerSales = (List<?>) managerSalesResponse.getPayload();

            // Менеджер должен видеть свою продажу № 4.
            assertTrue(
                    managerSales.stream().anyMatch(item ->
                            item instanceof Sale sale
                                    && SALE_ID.equals(sale.getSaleId())
                    ),
                    "Менеджер должен видеть собственную продажу"
            );

            // Продажа № 3 принадлежит другому пользователю.
            assertFalse(
                    managerSales.stream().anyMatch(item ->
                            item instanceof Sale sale
                                    && sale.getSaleId() == 3L
                    ),
                    "Менеджер не должен видеть чужую продажу"
            );

            // Проверка прямого доступа к чужой продаже.
            Response foreignSaleResponse = connection.send(
                    new Request(
                            RequestType.GET_SALE_BY_ID,
                            managerToken,
                            3L
                    )
            );

            assertEquals(
                    ResponseStatus.ERROR,
                    foreignSaleResponse.getStatus()
            );

            assertNull(foreignSaleResponse.getPayload());

            // 2. Создание заявки на рассрочку.
            Response createResponse = connection.send(
                    new Request(
                            RequestType.CREATE_INSTALLMENT_APPLICATION,
                            managerToken,
                            new CreateInstallmentApplicationData(
                                    SALE_ID,
                                    3,
                                    DOWN_PAYMENT_AMOUNT
                            )
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    createResponse.getStatus(),
                    createResponse.getMessage()
            );

            assertNotNull(createResponse.getPayload());

            applicationId = (Long) createResponse.getPayload();

            assertTrue(applicationId > 0);

            // 3. Получение списка заявок.
            Response listResponse = connection.send(
                    new Request(
                            RequestType.GET_INSTALLMENT_APPLICATIONS,
                            managerToken,
                            null
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    listResponse.getStatus()
            );

            assertInstanceOf(List.class, listResponse.getPayload());

            List<?> applications =
                    (List<?>) listResponse.getPayload();

            assertTrue(
                    applications.stream().anyMatch(item ->
                            item instanceof InstallmentApplication app
                                    && applicationId.equals(
                                    app.getApplicationId()
                            )
                    )
            );

            // 4. Получение заявки по ID.
            Response getResponse = connection.send(
                    new Request(
                            RequestType.GET_INSTALLMENT_APPLICATION_BY_ID,
                            managerToken,
                            applicationId
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    getResponse.getStatus()
            );

            assertInstanceOf(
                    InstallmentApplication.class,
                    getResponse.getPayload()
            );

            // 5. Авторизация специалиста.
            String specialistToken =
                    connection.login("specialist_test");
            // Проверка доступа специалиста к списку заявок.
            Response specialistApplicationsResponse = connection.send(
                    new Request(
                            RequestType.GET_INSTALLMENT_APPLICATIONS,
                            specialistToken,
                            null
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    specialistApplicationsResponse.getStatus()
            );

            assertInstanceOf(
                    List.class,
                    specialistApplicationsResponse.getPayload()
            );

            List<?> specialistApplications =
                    (List<?>) specialistApplicationsResponse.getPayload();

            assertTrue(
                    specialistApplications.stream().anyMatch(item ->
                            item instanceof InstallmentApplication app
                                    && applicationId.equals(app.getApplicationId())
                    ),
                    "Специалист должен видеть заявку на рассрочку"
            );

            // Проверка получения конкретной заявки специалистом.
            Response specialistApplicationResponse = connection.send(
                    new Request(
                            RequestType.GET_INSTALLMENT_APPLICATION_BY_ID,
                            specialistToken,
                            applicationId
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    specialistApplicationResponse.getStatus()
            );

            assertInstanceOf(
                    InstallmentApplication.class,
                    specialistApplicationResponse.getPayload()
            );
            // Проверка доступа специалиста к списку продаж.
            Response specialistSalesResponse = connection.send(
                    new Request(
                            RequestType.GET_SALES,
                            specialistToken,
                            null
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    specialistSalesResponse.getStatus()
            );

            assertInstanceOf(
                    List.class,
                    specialistSalesResponse.getPayload()
            );

            List<?> specialistSales =
                    (List<?>) specialistSalesResponse.getPayload();

            // Специалист должен видеть продажу № 4,
            // поскольку для неё создана заявка на рассрочку.
            assertTrue(
                    specialistSales.stream().anyMatch(item ->
                            item instanceof Sale sale
                                    && SALE_ID.equals(sale.getSaleId())
                    ),
                    "Специалист должен видеть продажу с заявкой на рассрочку"
            );

            // Продажа № 3 не имеет заявки на рассрочку.
            assertFalse(
                    specialistSales.stream().anyMatch(item ->
                            item instanceof Sale sale
                                    && sale.getSaleId() == 3L
                    ),
                    "Специалист не должен видеть продажу без заявки"
            );

            // Проверка прямого доступа к продаже № 4.
            Response accessibleSaleResponse = connection.send(
                    new Request(
                            RequestType.GET_SALE_BY_ID,
                            specialistToken,
                            SALE_ID
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    accessibleSaleResponse.getStatus()
            );

            assertInstanceOf(
                    Sale.class,
                    accessibleSaleResponse.getPayload()
            );

            // Проверка прямого доступа к продаже № 3.
            Response inaccessibleSaleResponse = connection.send(
                    new Request(
                            RequestType.GET_SALE_BY_ID,
                            specialistToken,
                            3L
                    )
            );

            assertEquals(
                    ResponseStatus.ERROR,
                    inaccessibleSaleResponse.getStatus()
            );

            assertNull(inaccessibleSaleResponse.getPayload());

            // 6. Утверждение заявки.
            Response reviewResponse = connection.send(
                    new Request(
                            RequestType.REVIEW_APPLICATION,
                            specialistToken,
                            new ReviewApplicationData(
                                    applicationId,
                                    InstallmentApplicationStatus.APPROVED,
                                    null
                            )
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    reviewResponse.getStatus(),
                    reviewResponse.getMessage()
            );

            InstallmentApplication reviewedApplication =
                    (InstallmentApplication) reviewResponse.getPayload();

            assertEquals(
                    InstallmentApplicationStatus.APPROVED,
                    reviewedApplication.getStatus()
            );
            // Специалист должен иметь доступ к графику платежей.
            Response specialistScheduleResponse = connection.send(
                    new Request(
                            RequestType.GET_PAYMENT_SCHEDULE,
                            specialistToken,
                            applicationId
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    specialistScheduleResponse.getStatus()
            );

            assertInstanceOf(
                    List.class,
                    specialistScheduleResponse.getPayload()
            );

            List<?> specialistSchedule =
                    (List<?>) specialistScheduleResponse.getPayload();

            assertEquals(
                    3,
                    specialistSchedule.size(),
                    "Специалист должен видеть все три платежа графика"
            );
            // 7. Получение графика платежей.
            Response scheduleResponse = connection.send(
                    new Request(
                            RequestType.GET_PAYMENT_SCHEDULE,
                            managerToken,
                            applicationId
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    scheduleResponse.getStatus()
            );

            assertInstanceOf(List.class, scheduleResponse.getPayload());

            List<?> schedule =
                    (List<?>) scheduleResponse.getPayload();

            assertEquals(3, schedule.size());

            // 8. Регистрация первоначального взноса.
            Response paymentResponse = connection.send(
                    new Request(
                            RequestType.REGISTER_PAYMENT,
                            managerToken,
                            new RegisterPaymentData(
                                    SALE_ID,
                                    applicationId,
                                    null,
                                    LocalDateTime.now(),
                                    DOWN_PAYMENT_AMOUNT,
                                    PaymentMethod.CASH,
                                    PaymentPurpose.DOWN_PAYMENT,
                                    referenceNumber
                            )
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    paymentResponse.getStatus(),
                    paymentResponse.getMessage()
            );

            assertInstanceOf(Payment.class, paymentResponse.getPayload());

            Payment registeredPayment =
                    (Payment) paymentResponse.getPayload();

            assertNotNull(registeredPayment.getPaymentId());
            assertEquals(
                    PaymentPurpose.DOWN_PAYMENT,
                    registeredPayment.getPaymentPurpose()
            );
            // Специалист должен иметь доступ к платежам по продаже.
            Response specialistPaymentsResponse = connection.send(
                    new Request(
                            RequestType.GET_PAYMENTS,
                            specialistToken,
                            new GetPaymentsData(SALE_ID, null)
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    specialistPaymentsResponse.getStatus()
            );

            assertInstanceOf(
                    List.class,
                    specialistPaymentsResponse.getPayload()
            );

            List<?> specialistPayments =
                    (List<?>) specialistPaymentsResponse.getPayload();

            assertTrue(
                    specialistPayments.stream().anyMatch(item ->
                            item instanceof Payment payment
                                    && referenceNumber.equals(
                                    payment.getReferenceNumber()
                            )
                    ),
                    "Специалист должен видеть зарегистрированный первоначальный взнос"
            );
            // 9. Получение платежей по продаже.
            Response paymentsResponse = connection.send(
                    new Request(
                            RequestType.GET_PAYMENTS,
                            managerToken,
                            new GetPaymentsData(SALE_ID, null)
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    paymentsResponse.getStatus()
            );

            assertInstanceOf(List.class, paymentsResponse.getPayload());

            List<?> payments =
                    (List<?>) paymentsResponse.getPayload();

            assertTrue(
                    payments.stream().anyMatch(item ->
                            item instanceof Payment payment
                                    && referenceNumber.equals(
                                    payment.getReferenceNumber()
                            )
                    )
            );
        }
    }

    private UserDao createUserDao() {
        String passwordHash =
                passwordHasher.hashPassword("password123");

        return new UserDao() {
            @Override
            public List<User> findAll() {
                return List.of(ADMIN, MANAGER, SPECIALIST);
            }

            @Override
            public Optional<User> findById(Long userId) {
                if (ADMIN.getUserId().equals(userId)) {
                    return Optional.of(ADMIN);
                }

                if (MANAGER.getUserId().equals(userId)) {
                    return Optional.of(MANAGER);
                }
                if (SPECIALIST.getUserId().equals(userId)) {
                    return Optional.of(SPECIALIST);
                }
                return Optional.empty();
            }

            @Override
            public Optional<User> findByLogin(String login) {
                return findUser(login);
            }

            @Override
            public Optional<UserCredentials> findCredentialsByLogin(
                    String login
            ) {
                return findUser(login)
                        .map(user ->
                                new UserCredentials(user, passwordHash)
                        );
            }

            private Optional<User> findUser(String login) {
                if (ADMIN.getLogin().equals(login)) {
                    return Optional.of(ADMIN);
                }

                if (MANAGER.getLogin().equals(login)) {
                    return Optional.of(MANAGER);
                }
                if (SPECIALIST.getLogin().equals(login)) {
                    return Optional.of(SPECIALIST);
                }
                return Optional.empty();
            }
        };
    }

    private TestConnection openConnection() throws Exception {
        AuthService authService = new AuthService(
                userDao,
                passwordHasher,
                new SessionManager(300)
        );

        ServerSocket listener = new ServerSocket(0);

        Socket clientSocket = new Socket(
                "127.0.0.1",
                listener.getLocalPort()
        );

        Socket serverSocket = listener.accept();
        listener.close();

        clientSocket.setSoTimeout(5000);

        ClientHandler handler = new ClientHandler(
                serverSocket,
                authService,
                null,
                userDao,
                saleService,
                installmentService,
                paymentService
        );

        Thread handlerThread = new Thread(
                handler,
                "client-handler-installment-test"
        );

        handlerThread.start();

        ObjectOutputStream output = new ObjectOutputStream(
                clientSocket.getOutputStream()
        );
        output.flush();

        ObjectInputStream input = new ObjectInputStream(
                clientSocket.getInputStream()
        );

        return new TestConnection(
                clientSocket,
                handlerThread,
                output,
                input
        );
    }

    private static class TestConnection implements AutoCloseable {

        private final Socket clientSocket;
        private final Thread handlerThread;
        private final ObjectOutputStream output;
        private final ObjectInputStream input;

        private TestConnection(
                Socket clientSocket,
                Thread handlerThread,
                ObjectOutputStream output,
                ObjectInputStream input
        ) {
            this.clientSocket = clientSocket;
            this.handlerThread = handlerThread;
            this.output = output;
            this.input = input;
        }

        private Response send(Request request) throws Exception {
            output.writeObject(request);
            output.flush();
            output.reset();

            return (Response) input.readObject();
        }

        private String login(String login) throws Exception {
            Response response = send(
                    new Request(
                            RequestType.LOGIN,
                            null,
                            new LoginRequestData(
                                    login,
                                    "password123"
                            )
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    response.getStatus(),
                    response.getMessage()
            );

            LoginResult result =
                    (LoginResult) response.getPayload();

            assertNotNull(result.sessionToken());

            return result.sessionToken();
        }

        @Override
        public void close() throws Exception {
            try {
                if (!clientSocket.isClosed()
                        && handlerThread.isAlive()) {
                    send(
                            new Request(
                                    RequestType.DISCONNECT,
                                    null,
                                    null
                            )
                    );
                }
            } finally {
                clientSocket.close();
                handlerThread.join(3000);

                if (handlerThread.isAlive()) {
                    handlerThread.interrupt();
                }
            }
        }
    }
}
