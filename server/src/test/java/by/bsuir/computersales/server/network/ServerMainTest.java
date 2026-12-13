
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;

import java.net.ServerSocket;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ServerMainTest {
    private static DatabaseManager testDatabaseManager;

    @BeforeAll
    static void requireTestDatabase() {
        Assumptions.assumeTrue(
                Files.exists(Path.of("..", "server-test.properties")),
                "Тесты ServerMainTest требуют файл server-test.properties"
        );

        testDatabaseManager =
                DatabaseTestSupport.createDatabaseManagerOrSkip();
    }

    @AfterAll
    static void closeTestDatabase() {
        if (testDatabaseManager != null) {
            testDatabaseManager.close();
        }
    }
    @TempDir
    Path tempDir;

    @Test
    void shouldContinueAcceptingClientsAfterDeserializationError()
            throws Exception {

        // Создаём временную конфигурацию с динамическим портом.
        Path sourceConfig = Path.of("..", "server-test.properties");

        String configuration = Files.readString(sourceConfig)
                .replace(
                        "server.port=8080",
                        "server.port=0"
                );

        Path testConfigFile = tempDir.resolve("server-test.properties");
        Files.writeString(testConfigFile, configuration);

        ServerConfig config = ServerConfig.load(testConfigFile);
        ServerMain server = new ServerMain(config);

        AtomicReference<Throwable> startupError = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Throwable exception) {
                startupError.set(exception);
            }
        }, "server-main-test");

        try {
            // Запускаем настоящий сервер.
            serverThread.start();

            // Ожидаем, пока сервер начнёт принимать подключения.
            long deadline = System.currentTimeMillis() + 5000;

            while (server.getLocalPort() < 1
                    && System.currentTimeMillis() < deadline) {

                if (startupError.get() != null) {
                    fail("Не удалось запустить сервер", startupError.get());
                }

                Thread.sleep(50);
            }

            int port = server.getLocalPort();

            assertTrue(
                    port > 0,
                    "Сервер должен запуститься на свободном порту"
            );

            // Первое подключение отправляет запрещённый объект.
            try (Socket firstClient = new Socket(
                    "127.0.0.1",
                    port
            )) {
                firstClient.setSoTimeout(3000);

                ObjectOutputStream output = new ObjectOutputStream(
                        firstClient.getOutputStream()
                );
                output.flush();

                ObjectInputStream input = new ObjectInputStream(
                        firstClient.getInputStream()
                );

                // Отправляем запрещённый объект.
// Сервер может закрыть соединение ещё во время записи,
// поэтому IOException при отправке здесь допустим.
                try {
                    output.writeObject(new HashMap<>());
                    output.flush();
                } catch (IOException e) {
                    // Ожидаемое поведение: сервер мог уже отклонить объект
                    // и закрыть соединение.
                }

// Сервер должен закрыть соединение после ошибки
// десериализации запрещённого класса.
                IOException readException = assertThrows(
                        IOException.class,
                        input::readObject
                );

// Тайм-аут не считается подтверждением закрытия соединения.
                if (readException instanceof java.net.SocketTimeoutException) {
                    fail("Сервер не закрыл соединение после запрещённого объекта");
                }
            }

            // Второе подключение должно успешно обслуживаться.
            try (Socket secondClient = new Socket(
                    "127.0.0.1",
                    port
            )) {
                secondClient.setSoTimeout(3000);

                ObjectOutputStream output = new ObjectOutputStream(
                        secondClient.getOutputStream()
                );
                output.flush();

                ObjectInputStream input = new ObjectInputStream(
                        secondClient.getInputStream()
                );

                Request request = new Request(
                        RequestType.DISCONNECT,
                        null,
                        null
                );

                output.writeObject(request);
                output.flush();

                Response response =
                        (Response) input.readObject();

                assertNotNull(response);

                assertEquals(
                        request.getRequestId(),
                        response.getRequestId()
                );

                assertEquals(
                        ResponseStatus.SUCCESS,
                        response.getStatus()
                );
            }

        } finally {
            // Останавливаем сервер и дожидаемся завершения потока.
            server.stop();
            serverThread.join(7000);
        }

        assertFalse(
                serverThread.isAlive(),
                "Поток сервера должен завершиться после остановки"
        );

        assertNull(
                startupError.get(),
                "Во время работы сервера не должно возникать ошибок запуска"
        );
    }
    @Test
    void shouldThrowIOExceptionWhenServerPortIsAlreadyInUse()
            throws Exception {

        // Занимаем случайный свободный порт.
        try (ServerSocket occupiedSocket = new ServerSocket(0)) {

            int occupiedPort = occupiedSocket.getLocalPort();

            // Создаём конфигурацию сервера с занятым портом.
            Path sourceConfig = Path.of("..", "server-test.properties");

            String configuration = Files.readString(sourceConfig)
                    .replace(
                            "server.port=8080",
                            "server.port=" + occupiedPort
                    );

            Path testConfigFile = tempDir.resolve(
                    "server-port-conflict.properties"
            );

            Files.writeString(testConfigFile, configuration);

            ServerConfig config = ServerConfig.load(testConfigFile);
            ServerMain server = new ServerMain(config);

            // Запуск должен завершиться IOException.
            assertThrows(
                    IOException.class,
                    server::start,
                    "Сервер должен сообщить об ошибке занятого порта"
            );

            // После неудачного запуска сокет должен быть закрыт.
            assertEquals(
                    -1,
                    server.getLocalPort(),
                    "Серверный сокет должен быть закрыт после ошибки запуска"
            );
        }
    }
    @Test
    void shouldStopServerWhileWaitingForClients() throws Exception {

        Path sourceConfig = Path.of("..", "server-test.properties");

        String configuration = Files.readString(sourceConfig)
                .replace(
                        "server.port=8080",
                        "server.port=0"
                );

        Path testConfigFile = tempDir.resolve(
                "server-stop-test.properties"
        );

        Files.writeString(testConfigFile, configuration);

        ServerConfig config = ServerConfig.load(testConfigFile);
        ServerMain server = new ServerMain(config);

        AtomicReference<Throwable> serverError = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Throwable exception) {
                serverError.set(exception);
            }
        }, "server-stop-test");

        try {
            serverThread.start();

            long deadline = System.currentTimeMillis() + 5000;

            while (server.getLocalPort() < 1
                    && System.currentTimeMillis() < deadline) {

                if (serverError.get() != null) {
                    fail("Не удалось запустить сервер", serverError.get());
                }

                Thread.sleep(50);
            }

            assertTrue(
                    server.getLocalPort() > 0,
                    "Сервер должен запуститься"
            );

        } finally {
            server.stop();
            serverThread.join(7000);
        }

        assertFalse(
                serverThread.isAlive(),
                "Поток сервера должен завершиться после остановки"
        );

        assertNull(
                serverError.get(),
                "Штатная остановка не должна приводить к ошибке"
        );

        assertEquals(
                -1,
                server.getLocalPort(),
                "После остановки серверный порт должен быть недоступен"
        );
    }
    @Test
    void shouldCloseActiveClientConnectionsWhenServerStops()
            throws Exception {

        Path sourceConfig = Path.of("..", "server-test.properties");

        String configuration = Files.readString(sourceConfig)
                .replace(
                        "server.port=8080",
                        "server.port=0"
                );

        Path testConfigFile = tempDir.resolve(
                "server-stop-active-client.properties"
        );

        Files.writeString(testConfigFile, configuration);

        ServerConfig config = ServerConfig.load(testConfigFile);
        ServerMain server = new ServerMain(config);

        AtomicReference<Throwable> serverError = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Throwable exception) {
                serverError.set(exception);
            }
        }, "server-stop-active-client-test");

        try {
            serverThread.start();

            long deadline = System.currentTimeMillis() + 5000;

            while (server.getLocalPort() < 1
                    && System.currentTimeMillis() < deadline) {

                if (serverError.get() != null) {
                    fail("Не удалось запустить сервер", serverError.get());
                }

                Thread.sleep(50);
            }

            int port = server.getLocalPort();

            assertTrue(
                    port > 0,
                    "Сервер должен запуститься"
            );

            // Подключаем клиента, но не отправляем ему запрос.
            try (Socket client = new Socket("127.0.0.1", port)) {
                client.setSoTimeout(3000);

                ObjectOutputStream output = new ObjectOutputStream(
                        client.getOutputStream()
                );
                output.flush();

                // Создание входного потока завершает рукопожатие
                // и позволяет серверному обработчику перейти к readObject().
                ObjectInputStream input = new ObjectInputStream(
                        client.getInputStream()
                );

                // Клиент ничего не отправляет.
                // Останавливаем сервер с активным подключением.
                server.stop();

                // Сервер должен закрыть клиентский сокет.
                IOException readException = assertThrows(
                        IOException.class,
                        input::readObject,
                        "Соединение должно закрыться при остановке сервера"
                );

                assertFalse(
                        readException instanceof java.net.SocketTimeoutException,
                        "Ожидалось закрытие соединения, а не тайм-аут"
                );
            }

        } finally {
            // Дополнительная очистка на случай ошибки проверки.
            server.stop();
            serverThread.join(7000);
        }

        assertFalse(
                serverThread.isAlive(),
                "Поток сервера должен завершиться после остановки"
        );

        assertNull(
                serverError.get(),
                "Штатная остановка сервера не должна приводить к ошибке"
        );

        assertEquals(
                -1,
                server.getLocalPort(),
                "После остановки серверный порт должен быть недоступен"
        );
    }

    @Test
    void shouldHandleTwoClientsConcurrently() throws Exception {

        Path sourceConfig = Path.of("..", "server-test.properties");

        String configuration = Files.readString(sourceConfig)
                .replace("server.port=8080", "server.port=0")
                .replace("server.thread-pool-size=20", "server.thread-pool-size=2");

        Path testConfigFile = tempDir.resolve(
                "server-concurrent-clients.properties"
        );

        Files.writeString(testConfigFile, configuration);

        ServerConfig config = ServerConfig.load(testConfigFile);
        ServerMain server = new ServerMain(config);

        AtomicReference<Throwable> serverError = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Throwable exception) {
                serverError.set(exception);
            }
        }, "server-concurrent-clients-test");

        try {
            serverThread.start();

            long deadline = System.currentTimeMillis() + 5000;

            while (server.getLocalPort() < 1
                    && System.currentTimeMillis() < deadline) {

                if (serverError.get() != null) {
                    fail("Не удалось запустить сервер", serverError.get());
                }

                Thread.sleep(50);
            }

            int port = server.getLocalPort();

            assertTrue(port > 0, "Сервер должен запуститься");

            try (Socket firstClient = new Socket("127.0.0.1", port);
                 Socket secondClient = new Socket("127.0.0.1", port)) {

                firstClient.setSoTimeout(3000);
                secondClient.setSoTimeout(3000);

                // Инициализируем потоки первого клиента.
                ObjectOutputStream firstOutput = new ObjectOutputStream(
                        firstClient.getOutputStream()
                );
                firstOutput.flush();

                ObjectInputStream firstInput = new ObjectInputStream(
                        firstClient.getInputStream()
                );

                // Инициализируем потоки второго клиента.
                ObjectOutputStream secondOutput = new ObjectOutputStream(
                        secondClient.getOutputStream()
                );
                secondOutput.flush();

                ObjectInputStream secondInput = new ObjectInputStream(
                        secondClient.getInputStream()
                );

                // Оба клиента отправляют запросы на отключение.
                Request firstRequest = new Request(
                        RequestType.DISCONNECT,
                        null,
                        null
                );

                Request secondRequest = new Request(
                        RequestType.DISCONNECT,
                        null,
                        null
                );

                firstOutput.writeObject(firstRequest);
                firstOutput.flush();

                secondOutput.writeObject(secondRequest);
                secondOutput.flush();

                Response firstResponse = (Response) firstInput.readObject();
                Response secondResponse = (Response) secondInput.readObject();

                assertEquals(
                        firstRequest.getRequestId(),
                        firstResponse.getRequestId()
                );

                assertEquals(
                        secondRequest.getRequestId(),
                        secondResponse.getRequestId()
                );

                assertEquals(
                        ResponseStatus.SUCCESS,
                        firstResponse.getStatus()
                );

                assertEquals(
                        ResponseStatus.SUCCESS,
                        secondResponse.getStatus()
                );
            }

        } finally {
            server.stop();
            serverThread.join(7000);
        }

        assertFalse(serverThread.isAlive());
        assertNull(serverError.get());
    }

    @Test
    void shouldRejectStartingAlreadyRunningServer() throws Exception {

        Path sourceConfig = Path.of("..", "server-test.properties");

        String configuration = Files.readString(sourceConfig)
                .replace(
                        "server.port=8080",
                        "server.port=0"
                );

        Path testConfigFile = tempDir.resolve(
                "server-already-running.properties"
        );

        Files.writeString(testConfigFile, configuration);

        ServerConfig config = ServerConfig.load(testConfigFile);
        ServerMain server = new ServerMain(config);

        AtomicReference<Throwable> serverError = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Throwable exception) {
                serverError.set(exception);
            }
        }, "server-already-running-test");

        try {
            serverThread.start();

            long deadline = System.currentTimeMillis() + 5000;

            while (server.getLocalPort() < 1
                    && System.currentTimeMillis() < deadline) {

                if (serverError.get() != null) {
                    fail("Не удалось запустить сервер", serverError.get());
                }

                Thread.sleep(50);
            }

            assertTrue(
                    server.getLocalPort() > 0,
                    "Первый запуск сервера должен пройти успешно"
            );

            int originalPort = server.getLocalPort();

            assertThrows(
                    IllegalStateException.class,
                    server::start,
                    "Повторный запуск работающего сервера должен быть запрещён"
            );

            assertEquals(
                    originalPort,
                    server.getLocalPort(),
                    "После отклонённого повторного запуска сервер должен продолжить работу"
            );

        } finally {
            server.stop();
            serverThread.join(7000);
        }

        assertFalse(serverThread.isAlive());
        assertNull(serverError.get());
    }
}
