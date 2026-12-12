
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.model.AuditEvent;

/**
 * Наблюдатель за событиями аудита.
 */
@FunctionalInterface
public interface AuditEventListener {

    /**
     * Вызывается при публикации события аудита.
     *
     * @param event событие аудита
     */
    void onAuditEvent(AuditEvent event);
}
