
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.AuditEvent;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuditDaoImplTest {

    private static DatabaseManager databaseManager;

    private AuditDao auditDao;

    @BeforeAll
    static void setUpDatabase() {
        databaseManager =
                DatabaseTestSupport.createDatabaseManagerOrSkip();
    }

    @AfterAll
    static void closeDatabase() {
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    @BeforeEach
    void setUp() {
        auditDao = new AuditDaoImpl(databaseManager);
    }

    @Test
    void createShouldSaveAuditEvent() {
        AuditEvent event = createEvent(
                "TEST_CREATE",
                "TEST_ENTITY",
                1001L
        );

        Long logId = auditDao.create(event);

        assertNotNull(logId);
        assertTrue(logId > 0);

        AuditEvent saved = auditDao.findAll().stream()
                .filter(item -> logId.equals(item.getLogId()))
                .findFirst()
                .orElseThrow();

        assertEquals(event.getUserId(), saved.getUserId());
        assertEquals(event.getAction(), saved.getAction());
        assertEquals(event.getEntityType(), saved.getEntityType());
        assertEquals(event.getEntityId(), saved.getEntityId());
        assertEquals(event.getDetails(), saved.getDetails());
    }

    @Test
    void findAllShouldReturnEventsOrderedByTimeDescending() {
        LocalDateTime eventTime = LocalDateTime.now();

        AuditEvent first = new AuditEvent(
                null,
                1L,
                eventTime,
                "TEST_ORDER_FIRST",
                "TEST_ENTITY",
                2001L,
                "Первое тестовое событие"
        );

        AuditEvent second = new AuditEvent(
                null,
                1L,
                eventTime,
                "TEST_ORDER_SECOND",
                "TEST_ENTITY",
                2002L,
                "Второе тестовое событие"
        );

        Long firstId = auditDao.create(first);
        Long secondId = auditDao.create(second);

        List<AuditEvent> events = auditDao.findAll();

        int firstIndex = -1;
        int secondIndex = -1;

        for (int i = 0; i < events.size(); i++) {
            Long currentId = events.get(i).getLogId();

            if (firstId.equals(currentId)) {
                firstIndex = i;
            }

            if (secondId.equals(currentId)) {
                secondIndex = i;
            }
        }

        assertTrue(firstIndex >= 0);
        assertTrue(secondIndex >= 0);
        assertTrue(secondIndex < firstIndex);
    }

    @Test
    void findAllShouldReturnAuditEvents() {
        Long logId = auditDao.create(createEvent(
                "TEST_FIND_ALL",
                "TEST_ENTITY",
                1002L
        ));

        List<AuditEvent> events = auditDao.findAll();

        assertTrue(events.stream().anyMatch(
                event -> logId.equals(event.getLogId())
        ));
    }

    @Test
    void findByUserIdShouldReturnOnlySpecifiedUserEvents() {
        Long userId = 1L;

        Long logId = auditDao.create(createEvent(
                "TEST_BY_USER",
                "TEST_ENTITY",
                1003L
        ));

        List<AuditEvent> events = auditDao.findByUserId(userId);

        assertFalse(events.isEmpty());

        assertTrue(events.stream().allMatch(
                event -> userId.equals(event.getUserId())
        ));

        assertTrue(events.stream().anyMatch(
                event -> logId.equals(event.getLogId())
        ));
    }

    @Test
    void createShouldAllowNullUserAndEntityId() {
        AuditEvent event = new AuditEvent(
                null,
                null,
                LocalDateTime.now(),
                "TEST_SYSTEM_EVENT",
                "SYSTEM",
                null,
                "Тестовое системное событие"
        );

        Long logId = auditDao.create(event);

        assertNotNull(logId);

        AuditEvent saved = auditDao.findAll().stream()
                .filter(item -> logId.equals(item.getLogId()))
                .findFirst()
                .orElseThrow();

        assertNull(saved.getUserId());
        assertNull(saved.getEntityId());
    }

    @Test
    void createShouldRejectNullEvent() {
        assertThrows(
                RuntimeException.class,
                () -> auditDao.create(null)
        );
    }

    @Test
    void createShouldRejectEventWithExistingId() {
        AuditEvent event = new AuditEvent(
                1L,
                1L,
                LocalDateTime.now(),
                "TEST_INVALID",
                "TEST_ENTITY",
                1004L,
                "Некорректное событие"
        );

        assertThrows(
                RuntimeException.class,
                () -> auditDao.create(event)
        );
    }

    @Test
    void findByUserIdShouldRejectNullId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> auditDao.findByUserId(null)
        );
    }

    @Test
    void findByUserIdShouldRejectZeroId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> auditDao.findByUserId(0L)
        );
    }

    @Test
    void findByUserIdShouldRejectNegativeId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> auditDao.findByUserId(-1L)
        );
    }

    private AuditEvent createEvent(
            String action,
            String entityType,
            Long entityId
    ) {
        return new AuditEvent(
                null,
                1L,
                LocalDateTime.now(),
                action,
                entityType,
                entityId,
                "Интеграционный тест аудита"
        );
    }
}
