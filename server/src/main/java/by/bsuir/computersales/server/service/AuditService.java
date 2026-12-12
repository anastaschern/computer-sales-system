
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.model.AuditEvent;
import by.bsuir.computersales.server.dao.AuditDao;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Сервис журнала аудита.
 *
 * Реализует наблюдателя и сохраняет полученные события
 * в базе данных.
 */
public class AuditService implements AuditEventListener {

    private final AuditDao auditDao;
    private final AuditEventPublisher publisher;

    public AuditService(AuditDao auditDao) {
        this.auditDao = Objects.requireNonNull(
                auditDao,
                "DAO аудита не должен быть null"
        );

        this.publisher = new AuditEventPublisher();
        this.publisher.addListener(this);
    }

    /**
     * Публикует событие аудита.
     */
    public void publishEvent(
            Long userId,
            String action,
            String entityType,
            Long entityId,
            String details
    ) {
        AuditEvent event = new AuditEvent(
                null,
                userId,
                LocalDateTime.now(),
                action,
                entityType,
                entityId,
                details
        );

        publisher.publish(event);
    }

    /**
     * Сохраняет опубликованное событие.
     */
    @Override
    public void onAuditEvent(AuditEvent event) {
        auditDao.create(event);
    }

    /**
     * Возвращает весь журнал аудита.
     */
    public List<AuditEvent> findAll() {
        return auditDao.findAll();
    }

    /**
     * Возвращает события указанного пользователя.
     */
    public List<AuditEvent> findByUserId(Long userId) {
        return auditDao.findByUserId(userId);
    }

    /**
     * Возвращает издатель событий.
     */
    public AuditEventPublisher getPublisher() {
        return publisher;
    }
}
