
package by.bsuir.computersales.client.network;

import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.*;

class ClientConnectionTest {

    @Test
    void shouldRejectNullOrBlankHost() {
        ClientConnection connection = new ClientConnection();

        assertThrows(IllegalArgumentException.class,
                () -> connection.connect(null, 8080));

        assertThrows(IllegalArgumentException.class,
                () -> connection.connect(" ", 8080));
    }

    @Test
    void shouldRejectInvalidPort() {
        ClientConnection connection = new ClientConnection();

        assertThrows(IllegalArgumentException.class,
                () -> connection.connect("localhost", 0));

        assertThrows(IllegalArgumentException.class,
                () -> connection.connect("localhost", 65536));
    }

    @Test
    void shouldRejectNullRequest() {
        ClientConnection connection = new ClientConnection();

        assertThrows(IllegalArgumentException.class,
                () -> connection.sendRequest(null));
    }

    @Test
    void shouldRejectRequestWhenNotConnected() {
        ClientConnection connection = new ClientConnection();

        Request request = new Request(RequestType.DISCONNECT, null, null);

        assertThrows(IOException.class,
                () -> connection.sendRequest(request));
    }

    @Test
    void shouldExchangeRequestAndResponse() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0);
             ClientConnection connection = new ClientConnection()) {

            Thread serverThread = new Thread(() -> {
                try (Socket socket = serverSocket.accept();
                     ObjectInputStream input =
                             new ObjectInputStream(socket.getInputStream());
                     ObjectOutputStream output =
                             new ObjectOutputStream(socket.getOutputStream())) {

                    Request request = (Request) input.readObject();

                    Response response = Response.success(
                            request.getRequestId(),
                            "Успешно",
                            null
                    );

                    output.writeObject(response);
                    output.flush();

                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            serverThread.start();

            connection.connect("127.0.0.1", serverSocket.getLocalPort());

            assertTrue(connection.isConnected());

            Request request = new Request(
                    RequestType.DISCONNECT,
                    null,
                    null
            );

            Response response = connection.sendRequest(request);

            assertNotNull(response);
            assertEquals(request.getRequestId(), response.getRequestId());
            assertEquals(ResponseStatus.SUCCESS, response.getStatus());

            serverThread.join(3000);
            assertFalse(serverThread.isAlive());
        }
    }


    @Test
    void shouldCloseConnection() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0);
             ClientConnection connection = new ClientConnection()) {

            Thread serverThread = new Thread(() -> {
                try (Socket socket = serverSocket.accept()) {
                    ObjectInputStream input =
                            new ObjectInputStream(socket.getInputStream());

                    ObjectOutputStream output =
                            new ObjectOutputStream(socket.getOutputStream());
                    output.flush();

                    // Ожидаем, пока клиент закроет соединение.
                    input.readObject();

                } catch (Exception ignored) {
                    // Клиент может закрыть сокет без DISCONNECT.
                }
            });

            serverThread.start();

            connection.connect("127.0.0.1", serverSocket.getLocalPort());

            assertTrue(connection.isConnected());

            connection.close();

            assertFalse(connection.isConnected());

            serverThread.join(3000);
            assertFalse(serverThread.isAlive());
        }
    }

}
