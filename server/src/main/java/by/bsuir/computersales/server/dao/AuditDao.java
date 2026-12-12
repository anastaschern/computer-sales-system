
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.AuditEvent;

import java.util.List;

/**
 * Интерфейс доступа к журналу аудита.
 */
public interface AuditDao {

    /**
     * Возвращает все записи журнала аудита.
     *
     * @return записи в порядке убывания времени события
     */
    List<AuditEvent> findAll();

    /**
     * Возвращает записи аудита конкретного пользователя.
     *
     * @param userId идентификатор пользователя
     * @return записи пользователя
     */
    List<AuditEvent> findByUserId(Long userId);

    /**
     * Сохраняет событие в журнале аудита.
     *
     * @param event событие аудита
     * @return идентификатор созданной записи
     */
    Long create(AuditEvent event);
}
