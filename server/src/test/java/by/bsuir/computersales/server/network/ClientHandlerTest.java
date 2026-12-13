
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.common.protocol.ErrorCode;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import org.junit.jupiter.api.Test;
import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.dto.ReportRequestData;
import by.bsuir.computersales.common.dto.ReportType;

import java.net.SocketTimeoutException;
import java.io.Serializable;
import java.util.List;
import java.util.HashMap;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClientHandlerTest {

    /**
     * Проверяет, что разрешённое перечисление RoleType
     * проходит фильтр десериализации.
     */
    @Test
    void shouldAcceptAllowedRoleTypeThroughInputFilter() throws Exception {
        try (TestConnection connection = openConnection()) {

            Request request = new Request(
                    RequestType.GET_PRODUCTS,
                    null,
                    RoleType.ADMIN
            );

            connection.output.writeObject(request);
            connection.output.flush();

            Response response =
                    (Response) connection.input.readObject();

            assertNotNull(response);

            assertEquals(
                    request.getRequestId(),
                    response.getRequestId()
            );

            assertEquals(
                    ResponseStatus.ERROR,
                    response.getStatus()
            );

            assertEquals(
                    ErrorCode.BUSINESS_RULE,
                    response.getErrorCode()
            );

            Request disconnectRequest = new Request(
                    RequestType.DISCONNECT,
                    null,
                    null
            );

            connection.output.writeObject(disconnectRequest);
            connection.output.flush();

            Response disconnectResponse =
                    (Response) connection.input.readObject();

            assertEquals(
                    ResponseStatus.SUCCESS,
                    disconnectResponse.getStatus()
            );

            connection.handlerThread.join(3000);

            assertFalse(connection.handlerThread.isAlive());
        }
    }
    /**
     * Проверяет, что ReportRequestData и ReportType
     * проходят фильтр десериализации при передаче через сокет.
     */
    @Test
    void shouldAcceptReportRequestDataThroughInputFilter() throws Exception {
        try (TestConnection connection = openConnection()) {

            ReportRequestData reportData = new ReportRequestData(
                    ReportType.PRODUCT_STOCK,
                    null,
                    null
            );

            Request request = new Request(
                    RequestType.GENERATE_REPORT,
                    null,
                    reportData
            );

            connection.output.writeObject(request);
            connection.output.flush();

            Response response =
                    (Response) connection.input.readObject();

            assertNotNull(response);

            assertEquals(
                    request.getRequestId(),
                    response.getRequestId()
            );

            // Ошибка сервиса допустима: в этом тесте он не подключён.
            // Главное — запрос должен пройти десериализацию.
            assertEquals(
                    ResponseStatus.ERROR,
                    response.getStatus()
            );

            Request disconnectRequest = new Request(
                    RequestType.DISCONNECT,
                    null,
                    null
            );

            connection.output.writeObject(disconnectRequest);
            connection.output.flush();

            Response disconnectResponse =
                    (Response) connection.input.readObject();

            assertEquals(
                    ResponseStatus.SUCCESS,
                    disconnectResponse.getStatus()
            );

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен штатно завершиться"
            );
        }
    }
    /**
     * Проверяет отклонение перечисления,
     * отсутствующего в списке разрешённых типов.
     */
    @Test
    void shouldRejectUnknownEnumThroughInputFilter() throws Exception {
        try (TestConnection connection = openConnection()) {

            Request request = new Request(
                    RequestType.GET_PRODUCTS,
                    null,
                    UnexpectedTestEnum.VALUE
            );

            try {
                connection.output.writeObject(request);
                connection.output.flush();

                assertThrows(
                        IOException.class,
                        () -> connection.input.readObject()
                );
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение во время отправки.
            }

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после отклонения неизвестного перечисления"
            );
        }
    }

    private enum UnexpectedTestEnum {
        VALUE
    }

    /**
     * Проверяет обработку запроса на отключение клиента.
     */
    @Test
    void shouldDisconnectClientSuccessfully() throws Exception {
        try (TestConnection connection = openConnection()) {

            Request request = new Request(
                    RequestType.DISCONNECT,
                    null,
                    null
            );

            connection.output.writeObject(request);
            connection.output.flush();

            Response response = (Response) connection.input.readObject();

            assertNotNull(response);
            assertEquals(
                    request.getRequestId(),
                    response.getRequestId()
            );
            assertEquals(
                    ResponseStatus.SUCCESS,
                    response.getStatus()
            );
            assertEquals(
                    "Соединение завершено.",
                    response.getMessage()
            );

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Поток обработки клиента должен завершиться"
            );
        }
    }

    /**
     * Проверяет ответ сервера на неподдерживаемый запрос.
     */
    @Test
    void shouldReturnErrorForUnimplementedRequest() throws Exception {
        try (TestConnection connection = openConnection()) {

            Request request = new Request(
                    RequestType.GET_PRODUCTS,
                    null,
                    "product-filter"
            );

            connection.output.writeObject(request);
            connection.output.flush();

            Response response = (Response) connection.input.readObject();

            assertNotNull(response);
            assertEquals(
                    request.getRequestId(),
                    response.getRequestId()
            );
            assertEquals(
                    ResponseStatus.ERROR,
                    response.getStatus()
            );
            assertEquals(
                    ErrorCode.BUSINESS_RULE,
                    response.getErrorCode()
            );
            assertEquals(
                    "Обработка данного запроса пока не реализована.",
                    response.getMessage()
            );

            // Отправляем запрос отключения,
            // чтобы корректно завершить обработчик.
            Request disconnectRequest = new Request(
                    RequestType.DISCONNECT,
                    null,
                    null
            );

            connection.output.writeObject(disconnectRequest);
            connection.output.flush();

            Response disconnectResponse =
                    (Response) connection.input.readObject();

            assertEquals(
                    ResponseStatus.SUCCESS,
                    disconnectResponse.getStatus()
            );

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Поток обработки клиента должен завершиться"
            );
        }
    }

    /**
     * Проверяет, что сервер принимает DTO продажи
     * через фильтр десериализации.
     */
    @Test
    void shouldAcceptCreateSaleDataThroughInputFilter() throws Exception {
        try (TestConnection connection = openConnection()) {

            CreateSaleData saleData = new CreateSaleData(
                    10L,
                    PaymentType.FULL_PAYMENT,
                    List.of(
                            new SaleItemData(1L, 2),
                            new SaleItemData(2L, 3)
                    )
            );

            Request request = new Request(
                    RequestType.CREATE_SALE,
                    null,
                    saleData
            );

            connection.output.writeObject(request);
            connection.output.flush();

            Response response =
                    (Response) connection.input.readObject();

            assertNotNull(response);

            assertEquals(
                    request.getRequestId(),
                    response.getRequestId()
            );

            // BUSINESS_RULE означает, что объект был принят,
            // десериализован и дошёл до обработки запроса.
            assertEquals(
                    ResponseStatus.ERROR,
                    response.getStatus()
            );

            assertEquals(
                    ErrorCode.BUSINESS_RULE,
                    response.getErrorCode()
            );

            // Корректно завершаем соединение.
            Request disconnectRequest = new Request(
                    RequestType.DISCONNECT,
                    null,
                    null
            );

            connection.output.writeObject(disconnectRequest);
            connection.output.flush();

            Response disconnectResponse =
                    (Response) connection.input.readObject();

            assertEquals(
                    ResponseStatus.SUCCESS,
                    disconnectResponse.getStatus()
            );

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Поток обработки клиента должен завершиться"
            );
        }
    }

    /**
     * Проверяет отклонение сериализованного класса,
     * отсутствующего в списке разрешённых.
     */
    @Test
    void shouldRejectDisallowedSerializedClass() throws Exception {
        try (TestConnection connection = openConnection()) {

            try {
                connection.output.writeObject(new HashMap<>());
                connection.output.flush();

                assertThrows(
                        IOException.class,
                        () -> connection.input.readObject()
                );
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение непосредственно
                // во время отправки запрещённого объекта.
            }

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после получения запрещённого класса"
            );
        }
    }
    /**
     * Проверяет отклонение запроса с глубиной вложенности
     * объектов, превышающей установленный лимит.
     */
    @Test
    void shouldRejectObjectGraphExceedingMaximumDepth() throws Exception {
        try (TestConnection connection = openConnection()) {

            Serializable nestedObject = "nested-value";

            // Создаём цепочку из 25 уровней вложенных массивов.
            for (int i = 0; i < 25; i++) {
                nestedObject = new Object[]{nestedObject};
            }

            Request request = new Request(
                    RequestType.GET_PRODUCTS,
                    null,
                    nestedObject
            );

            try {
                connection.output.writeObject(request);
                connection.output.flush();

                assertThrows(
                        IOException.class,
                        () -> connection.input.readObject()
                );
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение во время отправки.
            }

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после получения слишком глубоко вложенного объекта"
            );
        }
    }
    /**
     * Проверяет отклонение запроса, размер сериализуемого потока
     * которого превышает установленный лимит в 1 МБ.
     */
    @Test
    void shouldRejectObjectExceedingMaximumStreamBytes() throws Exception {
        try (TestConnection connection = openConnection()) {

            // Строка размером более 1 МБ.
            String largePayload = "a".repeat(1_100_000);

            Request request = new Request(
                    RequestType.GET_PRODUCTS,
                    null,
                    largePayload
            );

            try {
                connection.output.writeObject(request);
                connection.output.flush();

                assertThrows(
                        IOException.class,
                        () -> connection.input.readObject()
                );
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение непосредственно
                // во время отправки слишком большого объекта.
            }

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после получения слишком большого объекта"
            );
        }
    }
    /**
     * Проверяет отклонение запроса, содержащего больше ссылок
     * на объекты, чем разрешено настройками ObjectInputFilter.
     */
    @Test
    void shouldRejectObjectGraphExceedingMaximumReferences() throws Exception {
        try (TestConnection connection = openConnection()) {

            // Создаём массив из 1100 различных строк.
            // Размер массива не превышает лимит MAX_ARRAY_LENGTH.
            Serializable[] payload = new Serializable[1100];

            for (int i = 0; i < payload.length; i++) {
                payload[i] = "reference-" + i;
            }

            Request request = new Request(
                    RequestType.GET_PRODUCTS,
                    null,
                    payload
            );

            try {
                connection.output.writeObject(request);
                connection.output.flush();

                assertThrows(
                        IOException.class,
                        () -> connection.input.readObject()
                );
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение непосредственно
                // во время отправки объекта.
            }

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после превышения лимита ссылок"
            );
        }
    }
    /**
     * Проверяет закрытие соединения, если вместо Request
     * поступает объект другого разрешённого типа.
     */
    @Test
    void shouldCloseConnectionForUnexpectedObjectType() throws Exception {
        try (TestConnection connection = openConnection()) {

            connection.output.writeObject("unexpected-object");
            connection.output.flush();

            assertThrows(
                    IOException.class,
                    () -> connection.input.readObject()
            );

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после получения объекта, не являющегося Request"
            );
        }
    }

    /**
     * Проверяет отклонение массива, превышающего установленный лимит.
     */
    @Test
    void shouldRejectArrayExceedingMaximumLength() throws Exception {
        try (TestConnection connection = openConnection()) {

            byte[] oversizedArray = new byte[10_001];

            assertThrows(
                    IOException.class,
                    () -> {
                        connection.output.writeObject(oversizedArray);
                        connection.output.flush();
                        connection.input.readObject();
                    }
            );

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после получения слишком большого массива"
            );
        }
    }

    /**
     * Проверяет, что обработчик корректно завершается
     * после ошибки десериализации.
     */
    @Test
    void shouldCloseConnectionAfterDeserializationError() throws Exception {
        try (TestConnection connection = openConnection()) {

            // Отправляем объект запрещённого типа.
            try {
                connection.output.writeObject(new HashMap<>());
                connection.output.flush();
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение во время отправки.
            }

            connection.handlerThread.join(3000);

            assertFalse(
                    connection.handlerThread.isAlive(),
                    "Обработчик должен завершиться после ошибки десериализации"
            );

            assertFalse(
                    connection.clientSocket.isClosed(),
                    "Клиентский сокет закрывается отдельно при освобождении ресурсов теста"
            );
        }
    }

    /**
     * Проверяет, что ошибка одного клиента не мешает
     * обработке запросов от другого клиента.
     */
    @Test
    void shouldContinueHandlingOtherClientsAfterDeserializationError() throws Exception {

        // Первое подключение отправляет запрещённый объект.
        try (TestConnection firstConnection = openConnection()) {

            try {
                firstConnection.output.writeObject(new HashMap<>());
                firstConnection.output.flush();
            } catch (IOException ignored) {
                // Сервер мог закрыть соединение во время отправки.
            }

            firstConnection.handlerThread.join(3000);

            assertFalse(
                    firstConnection.handlerThread.isAlive(),
                    "Первый обработчик должен завершиться после ошибки"
            );

            // Создаём второе независимое подключение.
            try (TestConnection secondConnection = openConnection()) {

                Request request = new Request(
                        RequestType.GET_PRODUCTS,
                        null,
                        "product-filter"
                );

                secondConnection.output.writeObject(request);
                secondConnection.output.flush();

                Response response =
                        (Response) secondConnection.input.readObject();

                assertNotNull(response);

                assertEquals(
                        request.getRequestId(),
                        response.getRequestId()
                );

                assertEquals(
                        ResponseStatus.ERROR,
                        response.getStatus()
                );

                assertEquals(
                        ErrorCode.BUSINESS_RULE,
                        response.getErrorCode()
                );

                // Завершаем второе подключение штатно.
                Request disconnectRequest = new Request(
                        RequestType.DISCONNECT,
                        null,
                        null
                );

                secondConnection.output.writeObject(disconnectRequest);
                secondConnection.output.flush();

                Response disconnectResponse =
                        (Response) secondConnection.input.readObject();

                assertEquals(
                        ResponseStatus.SUCCESS,
                        disconnectResponse.getStatus()
                );

                secondConnection.handlerThread.join(3000);

                assertFalse(
                        secondConnection.handlerThread.isAlive(),
                        "Второй обработчик должен завершиться штатно"
                );
            }
        }
    }

    /**
     * Проверяет защиту конструктора от null вместо сокета.
     */
    @Test
    void shouldRejectNullSocket() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ClientHandler(null)
        );

    }

    /**
     * Создаёт пару локальных сокетов и запускает обработчик.
     */
    private TestConnection openConnection() throws IOException {
        ServerSocket listener = new ServerSocket(0);

        Socket clientSocket = new Socket(
                "127.0.0.1",
                listener.getLocalPort()
        );

        Socket serverSocket = listener.accept();
        listener.close();

        clientSocket.setSoTimeout(3000);

        Thread handlerThread = new Thread(
                new ClientHandler(serverSocket),
                "client-handler-test"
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

    /**
     * Хранит ресурсы тестового сетевого соединения.
     */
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

        @Override
        public void close() throws Exception {
            clientSocket.close();

            handlerThread.join(3000);

            if (handlerThread.isAlive()) {
                handlerThread.interrupt();
            }
        }
    }
}
