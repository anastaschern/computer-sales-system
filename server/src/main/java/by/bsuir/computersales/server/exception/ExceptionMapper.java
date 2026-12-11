
package by.bsuir.computersales.server.exception;

import by.bsuir.computersales.common.protocol.ErrorCode;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.Response;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Преобразует исключения приложения в ответы сервера.
 */
public final class ExceptionMapper {

    private static final Logger LOGGER =
            Logger.getLogger(ExceptionMapper.class.getName());

    private ExceptionMapper() {
        // Запрещаем создание экземпляров класса.
    }

    /**
     * Преобразует исключение в ответ клиенту.
     */
    public static Response toResponse(
            Request request,
            Exception exception
    ) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Запрос не может быть null"
            );
        }

        if (exception == null) {
            throw new IllegalArgumentException(
                    "Исключение не может быть null"
            );
        }

        // Ошибки аутентификации возвращаются со статусом UNAUTHORIZED.
        if (exception instanceof AuthenticationException authenticationException) {
            return Response.unauthorized(
                    request.getRequestId(),
                    authenticationException.getErrorCode(),
                    authenticationException.getMessage()
            );
        }

        // Обрабатываем остальные ошибки приложения.
        if (exception instanceof AppException appException) {

            // Внутренние ошибки не раскрывают подробности клиенту.
            if (appException.getErrorCode() == ErrorCode.INTERNAL) {
                LOGGER.log(
                        Level.SEVERE,
                        "Внутренняя ошибка приложения при обработке запроса: "
                                + request.getType(),
                        appException
                );
                return Response.error(
                        request.getRequestId(),
                        ErrorCode.INTERNAL,
                        "Внутренняя ошибка сервера"
                );
            }

            return Response.error(
                    request.getRequestId(),
                    appException.getErrorCode(),
                    appException.getMessage()
            );
        }

        // Неизвестные исключения также скрывают внутренние подробности.
        LOGGER.log(
                Level.SEVERE,
                "Непредвиденная ошибка при обработке запроса: "
                        + request.getType(),
                exception
        );
        return Response.error(
                request.getRequestId(),
                ErrorCode.INTERNAL,
                "Внутренняя ошибка сервера"
        );
    }
}
