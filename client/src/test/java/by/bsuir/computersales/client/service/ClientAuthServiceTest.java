
package by.bsuir.computersales.client.service;

import by.bsuir.computersales.common.dto.LoginResult;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.protocol.ErrorCode;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import org.junit.jupiter.api.Test;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ClientAuthServiceTest {

    private User createUser() {
        Role role = new Role(
                1L,
                RoleType.ADMIN,
                "Администратор"
        );

        return new User(
                1L,
                "admin",
                role,
                true,
                LocalDateTime.now()
        );
    }

    @Test
    void shouldRejectEmptyLogin() {
        try (ClientAuthService service = new ClientAuthService()) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.login("localhost", 8080, null, "password"));

            assertThrows(IllegalArgumentException.class,
                    () -> service.login("localhost", 8080, " ", "password"));
        }
    }

    @Test
    void shouldRejectEmptyPassword() {
        try (ClientAuthService service = new ClientAuthService()) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.login("localhost", 8080, "admin", null));

            assertThrows(IllegalArgumentException.class,
                    () -> service.login("localhost", 8080, "admin", " "));
        }
    }

    @Test
    void shouldRejectAuthenticatedRequestBeforeLogin() {
        try (ClientAuthService service = new ClientAuthService()) {
            assertFalse(service.isAuthenticated());

            assertThrows(IllegalStateException.class,
                    () -> service.sendAuthenticatedRequest(
                            RequestType.GET_PRODUCTS,
                            null
                    ));
        }
    }

    @Test
    void shouldLoginSuccessfully() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0);
             ClientAuthService service = new ClientAuthService()) {

            User user = createUser();
            LoginResult loginResult = new LoginResult("test-token", user);

            Thread serverThread = new Thread(() -> {
                try (Socket socket = serverSocket.accept()) {
                    ObjectInputStream input =
                            new ObjectInputStream(socket.getInputStream());

                    ObjectOutputStream output =
                            new ObjectOutputStream(socket.getOutputStream());
                    output.flush();

                    Request request = (Request) input.readObject();

                    assertEquals(RequestType.LOGIN, request.getType());

                    output.writeObject(Response.success(
                            request.getRequestId(),
                            "Вход выполнен",
                            loginResult
                    ));
                    output.flush();

                    // Ожидаем закрытия соединения клиентом.
                    input.readObject();

                } catch (Exception ignored) {
                }
            });

            serverThread.start();

            LoginResult result = service.login(
                    "127.0.0.1",
                    serverSocket.getLocalPort(),
                    "admin",
                    "password"
            );

            assertEquals("test-token", result.sessionToken());
            assertEquals(user, service.getCurrentUser());
            assertEquals("test-token", service.getSessionToken());
            assertTrue(service.isAuthenticated());

            service.close();
            serverThread.join(3000);
        }
    }

    @Test
    void shouldRejectLoginWhenServerReturnsError() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0);
             ClientAuthService service = new ClientAuthService()) {

            Thread serverThread = new Thread(() -> {
                try (Socket socket = serverSocket.accept()) {
                    ObjectInputStream input =
                            new ObjectInputStream(socket.getInputStream());

                    ObjectOutputStream output =
                            new ObjectOutputStream(socket.getOutputStream());
                    output.flush();

                    Request request = (Request) input.readObject();

                    output.writeObject(Response.error(
                            request.getRequestId(),
                            ErrorCode.INVALID_CREDENTIALS,
                            "Неверный логин или пароль"
                    ));
                    output.flush();

                    input.readObject();

                } catch (Exception ignored) {
                }
            });

            serverThread.start();

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> service.login(
                            "127.0.0.1",
                            serverSocket.getLocalPort(),
                            "admin",
                            "wrong"
                    )
            );

            assertEquals("Неверный логин или пароль", exception.getMessage());
            assertFalse(service.isAuthenticated());

            service.close();
            serverThread.join(3000);
        }
    }

    @Test
    void shouldRejectForbiddenRequestTypesAfterLogin() {
        try (ClientAuthService service = new ClientAuthService()) {
            assertThrows(IllegalStateException.class,
                    () -> service.sendAuthenticatedRequest(
                            RequestType.LOGIN, null));

            assertThrows(IllegalStateException.class,
                    () -> service.sendAuthenticatedRequest(
                            RequestType.LOGOUT, null));

            assertThrows(IllegalStateException.class,
                    () -> service.sendAuthenticatedRequest(
                            RequestType.DISCONNECT, null));
        }
    }
}

