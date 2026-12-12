
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.model.AuditEvent;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Издатель событий аудита.
 *
 * Реализует паттерн Observer:
 * хранит подписчиков и уведомляет их о новых событиях.
 */
public class AuditEventPublisher {

    private final CopyOnWriteArrayList<AuditEventListener> listeners =
            new CopyOnWriteArrayList<>();

    /**
     * Добавляет наблюдателя.
     */
    public void addListener(AuditEventListener listener) {
        listeners.addIfAbsent(
                Objects.requireNonNull(
                        listener,
                        "Наблюдатель не должен быть null"
                )
        );
    }

    /**
     * Удаляет наблюдателя.
     */
    public void removeListener(AuditEventListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    /**
     * Публикует событие всем зарегистрированным наблюдателям.
     */
    public void publish(AuditEvent event) {
        Objects.requireNonNull(
                event,
                "Событие аудита не должно быть null"
        );

        for (AuditEventListener listener : listeners) {
            listener.onAuditEvent(event);
        }
    }

    /**
     * Возвращает количество зарегистрированных наблюдателей.
     */
    public int getListenerCount() {
        return listeners.size();
    }
}
