
package by.bsuir.computersales.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Событие журнала аудита.
 *
 * Содержит информацию о выполненном пользователем действии.
 */
public class AuditEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Long logId;
    private final Long userId;
    private final LocalDateTime eventTime;
    private final String action;
    private final String entityType;
    private final Long entityId;
    private final String details;

    public AuditEvent(
            Long logId,
            Long userId,
            LocalDateTime eventTime,
            String action,
            String entityType,
            Long entityId,
            String details
    ) {
        if (logId != null && logId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор записи аудита должен быть положительным"
            );
        }

        if (userId != null && userId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор пользователя должен быть положительным"
            );
        }

        if (eventTime == null) {
            throw new IllegalArgumentException(
                    "Время события не должно быть null"
            );
        }

        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException(
                    "Действие не должно быть пустым"
            );
        }

        if (entityType == null || entityType.isBlank()) {
            throw new IllegalArgumentException(
                    "Тип сущности не должен быть пустым"
            );
        }

        if (entityId != null && entityId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор сущности должен быть положительным"
            );
        }

        this.logId = logId;
        this.userId = userId;
        this.eventTime = eventTime;
        this.action = action.trim();
        this.entityType = entityType.trim();
        this.entityId = entityId;
        this.details = details;
    }

    public Long getLogId() {
        return logId;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDateTime getEventTime() {
        return eventTime;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public String getDetails() {
        return details;
    }

    @Override
    public String toString() {
        return "AuditEvent[" +
                "logId=" + logId +
                ", userId=" + userId +
                ", eventTime=" + eventTime +
                ", action='" + action + '\'' +
                ", entityType='" + entityType + '\'' +
                ", entityId=" + entityId +
                ", details='" + details + '\'' +
                ']';
    }
}
