package by.bsuir.computersales.server.network;

import by.bsuir.computersales.common.dto.LoginRequestData;
import by.bsuir.computersales.common.dto.LoginResult;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.protocol.ErrorCode;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import by.bsuir.computersales.server.dao.UserCredentials;
import by.bsuir.computersales.server.dao.UserDao;
import by.bsuir.computersales.server.security.PasswordHasher;
import by.bsuir.computersales.server.security.SessionManager;
import by.bsuir.computersales.server.service.AuthService;
import org.junit.jupiter.api.Test;
import by.bsuir.computersales.server.dao.RoleDao;
import by.bsuir.computersales.server.service.UserService;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ClientHandlerAccessTest {

    private static final String PASSWORD = "password123";

    private final PasswordHasher passwordHasher =
            new PasswordHasher();

    @Test
    void shouldDenyAdminReviewApplicationAndRegisterPayment()
            throws Exception {

        try (TestConnection connection = openConnection()) {
            String token = connection.login("admin");

            assertDenied(
                    connection,
                    token,
                    RequestType.REVIEW_APPLICATION
            );

            assertDenied(
                    connection,
                    token,
                    RequestType.REGISTER_PAYMENT
            );
        }
    }

    @Test
    void shouldDenySalesManagerReviewApplication()
            throws Exception {

        try (TestConnection connection = openConnection()) {
            String token = connection.login("manager");

            assertDenied(
                    connection,
                    token,
                    RequestType.REVIEW_APPLICATION
            );
        }
    }

    @Test
    void shouldDenyInstallmentSpecialistRegisterPaymentAndCreateSale()
            throws Exception {

        try (TestConnection connection = openConnection()) {
            String token = connection.login("specialist");

            assertDenied(
                    connection,
                    token,
                    RequestType.REGISTER_PAYMENT
            );

            assertDenied(
                    connection,
                    token,
                    RequestType.CREATE_SALE
            );
        }
    }

    @Test
    void shouldReturnInternalWhenProductDaoIsUnavailable()
            throws Exception {

        try (TestConnection connection = openConnection()) {
            String token = connection.login("admin");

            Response productsResponse = connection.send(
                    new Request(
                            RequestType.GET_PRODUCTS,
                            token,
                            null
                    )
            );

            assertEquals(
                    ResponseStatus.ERROR,
                    productsResponse.getStatus()
            );
            assertEquals(
                    ErrorCode.INTERNAL,
                    productsResponse.getErrorCode()
            );
            assertNull(productsResponse.getPayload());

            Response productResponse = connection.send(
                    new Request(
                            RequestType.GET_PRODUCT_BY_ID,
                            token,
                            1L
                    )
            );

            assertEquals(
                    ResponseStatus.ERROR,
                    productResponse.getStatus()
            );
            assertEquals(
                    ErrorCode.INTERNAL,
                    productResponse.getErrorCode()
            );
            assertNull(productResponse.getPayload());
        }
    }

    private void assertDenied(
            TestConnection connection,
            String token,
            RequestType requestType
    ) throws Exception {

        Response response = connection.send(
                new Request(
                        requestType,
                        token,
                        null
                )
        );

        assertEquals(
                ResponseStatus.ERROR,
                response.getStatus(),
                "Операция " + requestType + " должна быть запрещена"
        );

        assertEquals(
                ErrorCode.ACCESS_DENIED,
                response.getErrorCode(),
                "Сервер должен вернуть ACCESS_DENIED для " + requestType
        );

        assertNull(
                response.getPayload(),
                "Запрещённая операция не должна возвращать данные"
        );
    }

    private TestConnection openConnection() throws Exception {
        return openConnection(false);
    }

    private TestConnection openConnection(boolean failLogin) throws Exception {

        String passwordHash =
                passwordHasher.hashPassword(PASSWORD);

        User admin = createUser(
                1L,
                "admin",
                RoleType.ADMIN,
                "Администратор"
        );

        User manager = createUser(
                2L,
                "manager",
                RoleType.SALES_MANAGER,
                "Менеджер по продажам"
        );

        User specialist = createUser(
                3L,
                "specialist",
                RoleType.INSTALLMENT_SPECIALIST,
                "Специалист по рассрочке"
        );

        Map<Long, User> usersById = Map.of(
                1L, admin,
                2L, manager,
                3L, specialist
        );

        Map<String, User> usersByLogin = Map.of(
                "admin", admin,
                "manager", manager,
                "specialist", specialist
        );

        UserDao userDao = new UserDao() {

            @Override
            public List<User> findAll() {
                return List.copyOf(usersById.values());
            }

            @Override
            public Optional<User> findById(Long userId) {
                return Optional.ofNullable(usersById.get(userId));
            }

            @Override
            public Optional<User> findByLogin(String login) {
                return Optional.ofNullable(usersByLogin.get(login));
            }

            @Override
            public Optional<UserCredentials> findCredentialsByLogin(
                    String login
            ) {
                User user = usersByLogin.get(login);

                if (user == null) {
                    return Optional.empty();
                }

                return Optional.of(
                        new UserCredentials(user, passwordHash)
                );
            }
        };

        AuthService authService = new AuthService(
                userDao,
                passwordHasher,
                new SessionManager(300)
        ) {
            @Override
            public LoginResult login(String login, String password) {
                if (failLogin) {
                    throw new IllegalStateException(
                            "Test exception during authentication"
                    );
                }

                return super.login(login, password);
            }
        };
        RoleDao roleDao = new RoleDao() {
            @Override
            public List<Role> findAll() {
                return List.of();
            }

            @Override
            public Optional<Role> findById(Long roleId) {
                return Optional.empty();
            }

            @Override
            public Optional<Role> findByType(RoleType roleType) {
                return Optional.empty();
            }
        };

        UserService userService = new UserService(
                userDao,
                roleDao,
                passwordHasher,
                authService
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
                null,
                userDao,
                null,
                null,
                null,
                null,
                null,
                null,
                userService,
                null,
                null
        );

        Thread handlerThread = new Thread(
                handler,
                "client-handler-access-test"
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

    private User createUser(
            Long userId,
            String login,
            RoleType roleType,
            String roleName
    ) {
        return new User(
                userId,
                login,
                new Role(
                        userId,
                        roleType,
                        roleName
                ),
                true,
                LocalDateTime.now()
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
                                    PASSWORD
                            )
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    response.getStatus(),
                    "Авторизация пользователя " + login
                            + " должна пройти успешно"
            );

            LoginResult result =
                    (LoginResult) response.getPayload();

            assertNotNull(result.sessionToken());

            return result.sessionToken();
        }

        @Override
        public void close() throws Exception {
            try {
                clientSocket.close();
            } finally {
                handlerThread.join(3000);

                if (handlerThread.isAlive()) {
                    handlerThread.interrupt();
                    handlerThread.join(1000);
                }
            }
        }
    }


    @Test
    void shouldPreventAdminFromBlockingOwnAccount() throws Exception {
        try (TestConnection connection = openConnection()) {
            String token = connection.login("admin");

            Response response = connection.send(
                    new Request(
                            RequestType.BLOCK_USER,
                            token,
                            1L
                    )
            );

            assertEquals(ResponseStatus.ERROR, response.getStatus());
            assertEquals(ErrorCode.BUSINESS_RULE, response.getErrorCode());
            assertNull(response.getPayload());
        }
    }
    @Test
    void shouldReturnInternalAndKeepConnectionOpenAfterUnexpectedException()
            throws Exception {

        try (TestConnection connection = openConnection(true)) {
            Response errorResponse = connection.send(
                    new Request(
                            RequestType.LOGIN,
                            null,
                            new LoginRequestData("admin", PASSWORD)
                    )
            );

            assertEquals(
                    ResponseStatus.ERROR,
                    errorResponse.getStatus()
            );
            assertEquals(
                    ErrorCode.INTERNAL,
                    errorResponse.getErrorCode()
            );
            assertNull(errorResponse.getPayload());

            Response disconnectResponse = connection.send(
                    new Request(
                            RequestType.DISCONNECT,
                            null,
                            null
                    )
            );

            assertEquals(
                    ResponseStatus.SUCCESS,
                    disconnectResponse.getStatus()
            );
        }
    }
}