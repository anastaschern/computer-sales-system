
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.AuditEvent;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.DataAccessException;
import by.bsuir.computersales.server.exception.ValidationException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * JDBC-реализация доступа к журналу аудита.
 */
public class AuditDaoImpl implements AuditDao {

    private static final String SELECT_AUDIT_SQL = """
            SELECT log_id,
                   user_id,
                   event_time,
                   action,
                   entity_type,
                   entity_id,
                   details
            FROM audit_log
            """;

    private static final String INSERT_AUDIT_SQL = """
            INSERT INTO audit_log (
                user_id,
                event_time,
                action,
                entity_type,
                entity_id,
                details
            )
            VALUES (?, ?, ?, ?, ?, ?)
            RETURNING log_id
            """;

    private final DatabaseManager databaseManager;

    public AuditDaoImpl(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(
                databaseManager,
                "Менеджер базы данных не должен быть null"
        );
    }

    @Override
    public List<AuditEvent> findAll() {
        return executeListQuery(
                SELECT_AUDIT_SQL
                        + " ORDER BY event_time DESC, log_id DESC",
                null
        );
    }

    @Override
    public List<AuditEvent> findByUserId(Long userId) {
        validateId(userId);

        return executeListQuery(
                SELECT_AUDIT_SQL
                        + " WHERE user_id = ?"
                        + " ORDER BY event_time DESC, log_id DESC",
                userId
        );
    }

    @Override
    public Long create(AuditEvent event) {
        if (event == null) {
            throw new ValidationException(
                    "Событие аудита не должно быть null"
            );
        }

        if (event.getLogId() != null) {
            throw new ValidationException(
                    "При создании события идентификатор записи "
                            + "должен быть null"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(INSERT_AUDIT_SQL)) {

            if (event.getUserId() == null) {
                statement.setNull(1, java.sql.Types.BIGINT);
            } else {
                statement.setLong(1, event.getUserId());
            }

            statement.setTimestamp(
                    2,
                    Timestamp.valueOf(event.getEventTime())
            );

            statement.setString(3, event.getAction());
            statement.setString(4, event.getEntityType());

            if (event.getEntityId() == null) {
                statement.setNull(5, java.sql.Types.BIGINT);
            } else {
                statement.setLong(5, event.getEntityId());
            }

            statement.setString(6, event.getDetails());

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getLong("log_id");
                }

                throw new DataAccessException(
                        "База данных не вернула идентификатор "
                                + "записи аудита",
                        new SQLException(
                                "INSERT не вернул log_id"
                        )
                );
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось сохранить событие аудита",
                    exception
            );
        }
    }

    /**
     * Выполняет запрос и преобразует результат
     * в список событий аудита.
     */
    private List<AuditEvent> executeListQuery(
            String sql,
            Long userId
    ) {
        List<AuditEvent> events = new ArrayList<>();

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            if (userId != null) {
                statement.setLong(1, userId);
            }

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    events.add(mapRow(resultSet));
                }
            }

            return events;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось получить записи журнала аудита",
                    exception
            );
        }
    }

    /**
     * Преобразует строку результата запроса в AuditEvent.
     */
    private AuditEvent mapRow(ResultSet resultSet)
            throws SQLException {

        long userIdValue = resultSet.getLong("user_id");
        Long userId = resultSet.wasNull() ? null : userIdValue;

        long entityIdValue = resultSet.getLong("entity_id");
        Long entityId = resultSet.wasNull() ? null : entityIdValue;

        Timestamp eventTimestamp =
                resultSet.getTimestamp("event_time");

        return new AuditEvent(
                resultSet.getLong("log_id"),
                userId,
                eventTimestamp.toLocalDateTime(),
                resultSet.getString("action"),
                resultSet.getString("entity_type"),
                entityId,
                resultSet.getString("details")
        );
    }

    /**
     * Проверяет корректность идентификатора пользователя.
     */
    private void validateId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор пользователя должен быть положительным"
            );
        }
    }
}
