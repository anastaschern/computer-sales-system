
package by.bsuir.computersales.client.service;

import by.bsuir.computersales.client.network.ClientConnection;
import by.bsuir.computersales.common.dto.LoginRequestData;
import by.bsuir.computersales.common.dto.LoginResult;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;

import java.io.IOException;
import java.io.Serializable;

/**
 * Клиентский сервис авторизации и взаимодействия
 * с сервером в рамках пользовательской сессии.
 */
public class ClientAuthService implements AutoCloseable {

    private final ClientConnection connection;

    private String sessionToken;
    private User currentUser;

    public ClientAuthService() {
        this.connection = new ClientConnection();
    }

    /**
     * Выполняет авторизацию на сервере.
     */
    public synchronized LoginResult login(
            String host,
            int port,
            String login,
            String password
    ) throws IOException, ClassNotFoundException {

        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException(
                    "Введите логин."
            );
        }

        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException(
                    "Введите пароль."
            );
        }

        // Закрываем старое соединение перед новой авторизацией.
        connection.close();

        // Устанавливаем новое TCP-соединение.
        connection.connect(host, port);

        Request request = new Request(
                RequestType.LOGIN,
                null,
                new LoginRequestData(login, password)
        );

        Response response = connection.sendRequest(request);

        if (response.getStatus() != ResponseStatus.SUCCESS) {
            throw new IllegalStateException(
                    response.getMessage() == null
                            ? "Не удалось выполнить вход."
                            : response.getMessage()
            );
        }

        if (!(response.getPayload() instanceof LoginResult result)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный результат авторизации."
            );
        }

        this.sessionToken = result.sessionToken();
        this.currentUser = result.user();

        return result;
    }

    /**
     * Отправляет авторизованный запрос серверу.
     *
     * @param requestType тип запроса
     * @param payload данные запроса или null
     * @return ответ сервера
     */
    public synchronized Response sendAuthenticatedRequest(
            RequestType requestType,
            Serializable payload
    ) throws IOException, ClassNotFoundException {

        if (!isAuthenticated()) {
            throw new IllegalStateException(
                    "Для выполнения операции необходимо войти в систему."
            );
        }

        if (requestType == null) {
            throw new IllegalArgumentException(
                    "Тип запроса не может быть null."
            );
        }

        if (requestType == RequestType.LOGIN
                || requestType == RequestType.LOGOUT
                || requestType == RequestType.DISCONNECT) {

            throw new IllegalArgumentException(
                    "Этот тип запроса нельзя отправлять "
                            + "через метод авторизованных операций."
            );
        }

        if (!connection.isConnected()) {
            throw new IOException(
                    "Соединение с сервером отсутствует. "
                            + "Выполните вход повторно."
            );
        }

        Request request = new Request(
                requestType,
                sessionToken,
                payload
        );

        return connection.sendRequest(request);
    }

    /**
     * Завершает пользовательскую сессию.
     */
    public synchronized void logout()
            throws IOException, ClassNotFoundException {

        if (!connection.isConnected() || sessionToken == null) {
            sessionToken = null;
            currentUser = null;
            return;
        }

        Request request = new Request(
                RequestType.LOGOUT,
                sessionToken,
                null
        );

        try {
            Response response = connection.sendRequest(request);

            if (response.getStatus() != ResponseStatus.SUCCESS) {
                throw new IllegalStateException(
                        response.getMessage() == null
                                ? "Не удалось завершить сессию."
                                : response.getMessage()
                );
            }

        } finally {
            sessionToken = null;
            currentUser = null;
        }
    }

    public synchronized String getSessionToken() {
        return sessionToken;
    }

    public synchronized User getCurrentUser() {
        return currentUser;
    }

    public synchronized boolean isAuthenticated() {
        return sessionToken != null && currentUser != null;
    }

    /**
     * Закрывает сетевое соединение и очищает данные сессии.
     */
    @Override
    public synchronized void close() {
        connection.disconnect();
        sessionToken = null;
        currentUser = null;
    }
}
