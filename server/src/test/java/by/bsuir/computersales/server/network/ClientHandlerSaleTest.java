
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.LoginRequestData;
import by.bsuir.computersales.common.dto.LoginResult;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.protocol.ErrorCode;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import by.bsuir.computersales.server.dao.SaleDao;
import by.bsuir.computersales.server.dao.UserCredentials;
import by.bsuir.computersales.server.dao.UserDao;
import by.bsuir.computersales.server.security.PasswordHasher;
import by.bsuir.computersales.server.security.SessionManager;
import by.bsuir.computersales.server.service.AuthService;
import by.bsuir.computersales.server.service.SaleService;
import org.junit.jupiter.api.Test;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.Payment;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.InstallmentApplicationDao;
import by.bsuir.computersales.server.dao.PaymentDao;
import by.bsuir.computersales.server.dao.PaymentScheduleDao;
import by.bsuir.computersales.server.service.InstallmentService;

import java.nio.file.Path;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ClientHandlerSaleTest {

    private static final Long TEST_USER_ID = 1L;
    private static final Long CREATED_SALE_ID = 123L;

    private final PasswordHasher passwordHasher = new PasswordHasher();

    @Test
    void shouldGetSalesSuccessfully() throws Exception {
        try (TestConnection connection = openConnection()) {
            String token = connection.login();

            Response response = connection.send(
                    new Request(
                            RequestType.GET_SALES,
                            token,
                            null
                    )
            );

            assertEquals(ResponseStatus.SUCCESS, response.getStatus());
            assertNotNull(response.getPayload());
            assertInstanceOf(List.class, response.getPayload());

            List<?> sales = (List<?>) response.getPayload();
            assertTrue(sales.isEmpty());
        }
    }

    @Test
    void shouldReturnErrorWhenSaleDoesNotExist() throws Exception {
        try (TestConnection connection = openConnection()) {
            String token = connection.login();

            Response response = connection.send(
                    new Request(
                            RequestType.GET_SALE_BY_ID,
                            token,
                            999L
                    )
            );

            assertEquals(ResponseStatus.ERROR, response.getStatus());
            assertEquals(ErrorCode.BUSINESS_RULE, response.getErrorCode());
            assertNull(response.getPayload());
        }
    }

    @Test
    void shouldCreateSaleUsingAuthenticatedUserId() throws Exception {
        AtomicReference<Long> receivedUserId = new AtomicReference<>();

        try (TestConnection connection =
                     openConnection(receivedUserId)) {

            String token = connection.login();

            CreateSaleData saleData = new CreateSaleData(
                    10L,
                    PaymentType.FULL_PAYMENT,
                    new ArrayList<>(List.of(
                            new SaleItemData(1L, 2),
                            new SaleItemData(2L, 1)
                    ))
            );

            Response response = connection.send(
                    new Request(
                            RequestType.CREATE_SALE,
                            token,
                            saleData
                    )
            );

            assertEquals(ResponseStatus.SUCCESS, response.getStatus());
            assertEquals(CREATED_SALE_ID, response.getPayload());

            assertEquals(
                    TEST_USER_ID,
                    receivedUserId.get(),
                    "ID сотрудника должен браться из серверной сессии"
            );
        }
    }
    private InstallmentService createInstallmentService(
            SaleDao saleDao
    ) {
        InstallmentApplicationDao applicationDao =
                new InstallmentApplicationDao() {
                    @Override
                    public List<InstallmentApplication> findAll() {
                        return List.of();
                    }

                    @Override
                    public Optional<InstallmentApplication> findById(
                            Long applicationId
                    ) {
                        return Optional.empty();
                    }

                    @Override
                    public Optional<InstallmentApplication> findBySaleId(
                            Long saleId
                    ) {
                        return Optional.empty();
                    }

                    @Override
                    public List<InstallmentApplication> findByStatus(
                            InstallmentApplicationStatus status
                    ) {
                        return List.of();
                    }

                    @Override
                    public List<InstallmentApplication> findByReviewerId(
                            Long reviewerId
                    ) {
                        return List.of();
                    }

                    @Override
                    public Long create(
                            InstallmentApplication application
                    ) {
                        throw new UnsupportedOperationException();
                    }

                    @Override
                    public void update(
                            InstallmentApplication application
                    ) {
                        throw new UnsupportedOperationException();
                    }
                };

        PaymentScheduleDao paymentScheduleDao =
                new PaymentScheduleDao() {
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
                    public void createAll(
                            List<PaymentScheduleItem> items
                    ) {
                        throw new UnsupportedOperationException();
                    }

                    @Override
                    public void deleteByApplicationId(Long applicationId) {
                        throw new UnsupportedOperationException();
                    }
                };

        PaymentDao paymentDao = new PaymentDao() {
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
        };

        return new InstallmentService(
                applicationDao,
                paymentScheduleDao,
                paymentDao,
                saleDao,
                loadUnitTestConfig()
        );
    }
    private static ServerConfig loadUnitTestConfig() {
        try {
            Path configPath = Path.of(
                    ClientHandlerSaleTest.class
                            .getResource("/server-unit-test.properties")
                            .toURI()
            );

            return ServerConfig.load(configPath);

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Не удалось загрузить конфигурацию модульного теста",
                    exception
            );
        }
    }
    private TestConnection openConnection() throws Exception {
        return openConnection(new AtomicReference<>());
    }

    private TestConnection openConnection(
            AtomicReference<Long> receivedUserId
    ) throws Exception {

        User user = new User(
                TEST_USER_ID,
                "test-user",
                new Role(
                        1L,
                        RoleType.SALES_MANAGER,
                        "Менеджер по продажам"
                ),
                true,
                LocalDateTime.now()
        );

        String passwordHash =
                passwordHasher.hashPassword("password123");

        UserDao userDao = new UserDao() {
            @Override
            public List<User> findAll() {
                return List.of(user);
            }

            @Override
            public Optional<User> findById(Long userId) {
                return TEST_USER_ID.equals(userId)
                        ? Optional.of(user)
                        : Optional.empty();
            }

            @Override
            public Optional<User> findByLogin(String login) {
                return "test-user".equals(login)
                        ? Optional.of(user)
                        : Optional.empty();
            }

            @Override
            public Optional<UserCredentials> findCredentialsByLogin(
                    String login
            ) {
                if (!"test-user".equals(login)) {
                    return Optional.empty();
                }

                return Optional.of(
                        new UserCredentials(user, passwordHash)
                );
            }
        };

        SaleDao saleDao = new SaleDao() {
            @Override
            public List<by.bsuir.computersales.common.model.Sale> findAll() {
                return List.of();
            }

            @Override
            public Optional<by.bsuir.computersales.common.model.Sale>
            findById(Long saleId) {
                return Optional.empty();
            }

            @Override
            public List<by.bsuir.computersales.common.model.Sale>
            findByCustomerId(Long customerId) {
                return List.of();
            }

            @Override
            public List<by.bsuir.computersales.common.model.Sale>
            findByUserId(Long userId) {
                return List.of();
            }

            @Override
            public Long createSale(
                    Long userId,
                    CreateSaleData saleData
            ) {
                receivedUserId.set(userId);
                return CREATED_SALE_ID;
            }
        };

        AuthService authService = new AuthService(
                userDao,
                passwordHasher,
                new SessionManager(300)
        );

        SaleService saleService = new SaleService(saleDao);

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
                createInstallmentService(saleDao),
                null
        );

        Thread handlerThread = new Thread(
                handler,
                "client-handler-sale-test"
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

        private String login() throws Exception {
            Response response = send(
                    new Request(
                            RequestType.LOGIN,
                            null,
                            new LoginRequestData(
                                    "test-user",
                                    "password123"
                            )
                    )
            );

            assertEquals(ResponseStatus.SUCCESS, response.getStatus());

            LoginResult result =
                    (LoginResult) response.getPayload();

            assertNotNull(result.sessionToken());

            return result.sessionToken();
        }

        @Override
        public void close() throws Exception {
            try {
                if (clientSocket.isConnected()
                        && !clientSocket.isClosed()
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
