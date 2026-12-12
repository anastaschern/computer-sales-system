
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.model.AuditEvent;
import by.bsuir.computersales.server.dao.AuditDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AuditServiceTest {

    private FakeAuditDao auditDao;
    private AuditService auditService;

    @BeforeEach
    void setUp() {
        auditDao = new FakeAuditDao();
        auditService = new AuditService(auditDao);
    }

    @Test
    void publishEventShouldSaveEvent() {
        auditService.publishEvent(
                1L,
                "CREATE",
                "PRODUCT",
                10L,
                "Создан товар"
        );

        assertEquals(1, auditDao.events.size());

        AuditEvent event = auditDao.events.get(0);

        assertEquals(1L, event.getUserId());
        assertEquals("CREATE", event.getAction());
        assertEquals("PRODUCT", event.getEntityType());
        assertEquals(10L, event.getEntityId());
        assertEquals("Создан товар", event.getDetails());
        assertNotNull(event.getEventTime());
    }

    @Test
    void publishEventShouldAllowNullUserAndEntityId() {
        auditService.publishEvent(
                null,
                "LOGIN",
                "USER",
                null,
                "Вход в систему"
        );

        assertEquals(1, auditDao.events.size());

        AuditEvent event = auditDao.events.get(0);

        assertNull(event.getUserId());
        assertNull(event.getEntityId());
    }

    @Test
    void findAllShouldDelegateToDao() {
        AuditEvent event = createEvent(1L, "CREATE");

        auditDao.events.add(event);

        assertEquals(1, auditService.findAll().size());
        assertSame(event, auditService.findAll().get(0));
    }

    @Test
    void findByUserIdShouldDelegateToDao() {
        AuditEvent event = createEvent(2L, "UPDATE");

        auditDao.events.add(event);

        List<AuditEvent> result = auditService.findByUserId(2L);

        assertEquals(1, result.size());
        assertSame(event, result.get(0));
        assertEquals(2L, auditDao.lastRequestedUserId);
    }

    @Test
    void publisherShouldNotifyAdditionalListener() {
        List<AuditEvent> receivedEvents = new ArrayList<>();

        AuditEventListener listener = receivedEvents::add;
        auditService.getPublisher().addListener(listener);

        auditService.publishEvent(
                1L,
                "DELETE",
                "PRODUCT",
                5L,
                "Удаление товара"
        );

        assertEquals(1, receivedEvents.size());
        assertEquals("DELETE", receivedEvents.get(0).getAction());
        assertEquals(1, auditDao.events.size());
    }

    @Test
    void publisherShouldNotNotifyRemovedListener() {
        List<AuditEvent> receivedEvents = new ArrayList<>();

        AuditEventListener listener = receivedEvents::add;

        auditService.getPublisher().addListener(listener);
        auditService.getPublisher().removeListener(listener);

        auditService.publishEvent(
                1L,
                "CREATE",
                "CUSTOMER",
                3L,
                "Создание клиента"
        );

        assertTrue(receivedEvents.isEmpty());
        assertEquals(1, auditDao.events.size());
    }


    @Test
    void publisherShouldNotAddSameListenerTwice() {
        AuditEventListener listener = event -> {
        };

        int initialCount =
                auditService.getPublisher().getListenerCount();

        auditService.getPublisher().addListener(listener);
        auditService.getPublisher().addListener(listener);

        assertEquals(
                initialCount + 1,
                auditService.getPublisher().getListenerCount()
        );
    }

    @Test
    void publisherShouldIgnoreListenerThatWasNotRegistered() {
        int initialCount =
                auditService.getPublisher().getListenerCount();

        auditService.getPublisher().removeListener(
                event -> {
                }
        );

        assertEquals(
                initialCount,
                auditService.getPublisher().getListenerCount()
        );
    }


    @Test
    void publisherShouldRejectNullListener() {
        assertThrows(
                NullPointerException.class,
                () -> auditService.getPublisher().addListener(null)
        );
    }

    @Test
    void publisherShouldRejectNullEvent() {
        assertThrows(
                NullPointerException.class,
                () -> auditService.getPublisher().publish(null)
        );
    }

    @Test
    void auditServiceShouldRejectNullDao() {
        assertThrows(
                NullPointerException.class,
                () -> new AuditService(null)
        );
    }

    private AuditEvent createEvent(Long userId, String action) {
        return new AuditEvent(
                null,
                userId,
                LocalDateTime.now(),
                action,
                "TEST",
                1L,
                "Тестовое событие"
        );
    }

    private static class FakeAuditDao implements AuditDao {

        private final List<AuditEvent> events = new ArrayList<>();
        private Long lastRequestedUserId;

        @Override
        public List<AuditEvent> findAll() {
            return new ArrayList<>(events);
        }

        @Override
        public List<AuditEvent> findByUserId(Long userId) {
            lastRequestedUserId = userId;

            return events.stream()
                    .filter(event -> userId.equals(event.getUserId()))
                    .toList();
        }

        @Override
        public Long create(AuditEvent event) {
            events.add(event);
            return (long) events.size();
        }
    }
}
