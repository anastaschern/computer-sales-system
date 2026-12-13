package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.AuditEvent;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.ValidationException;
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
    private UserDao userDao;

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
        userDao = new UserDaoImpl(databaseManager);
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

        AuditEvent saved = findEventById(logId);

        assertEquals(event.getUserId(), saved.getUserId());
        assertEquals(event.getAction(), saved.getAction());
        assertEquals(event.getEntityType(), saved.getEntityType());
        assertEquals(event.getEntityId(), saved.getEntityId());
        assertEquals(event.getDetails(), saved.getDetails());
    }

    @Test
    void findAllShouldReturnEventsOrderedByTimeDescending() {
        LocalDateTime eventTime = LocalDateTime.now()
                .withNano(0);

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

        int firstIndex = findEventIndex(events, firstId);
        int secondIndex = findEventIndex(events, secondId);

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
        User user = userDao.findAll().stream()
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "В тестовой базе данных отсутствуют пользователи"
                ));

        Long userId = user.getUserId();

        Long logId = auditDao.create(createEvent(
                userId,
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

        AuditEvent saved = findEventById(logId);

        assertNull(saved.getUserId());
        assertNull(saved.getEntityId());
    }

    @Test
    void createShouldRejectNullEvent() {
        assertThrows(
                ValidationException.class,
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
                ValidationException.class,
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
        return createEvent(
                1L,
                action,
                entityType,
                entityId
        );
    }

    private AuditEvent createEvent(
            Long userId,
            String action,
            String entityType,
            Long entityId
    ) {
        return new AuditEvent(
                null,
                userId,
                LocalDateTime.now(),
                action,
                entityType,
                entityId,
                "Интеграционный тест аудита"
        );
    }

    private AuditEvent findEventById(Long logId) {
        return auditDao.findAll().stream()
                .filter(event -> logId.equals(event.getLogId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "Событие аудита не найдено: " + logId
                ));
     }

    private int findEventIndex(
            List<AuditEvent> events,
            Long logId
    ) {
        for (int i = 0; i < events.size(); i++) {
            if (logId.equals(events.get(i).getLogId())) {
                return i;
            }
        }

        return -1;
    }
}