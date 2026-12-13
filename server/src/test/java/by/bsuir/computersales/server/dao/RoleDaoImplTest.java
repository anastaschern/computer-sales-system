package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RoleDaoImplTest {

    private RoleDaoImpl createDao(DatabaseManager databaseManager) {
        return new RoleDaoImpl(databaseManager);
    }

    private DatabaseManager createDatabaseManager() {
        return DatabaseTestSupport.createDatabaseManagerOrSkip();
    }

    @Test
    void shouldFindAllRoles() {
        try (DatabaseManager databaseManager = createDatabaseManager()) {
            RoleDaoImpl roleDao = createDao(databaseManager);

            List<Role> roles = roleDao.findAll();

            assertEquals(countRoles(databaseManager), roles.size());

            assertTrue(roles.stream().anyMatch(
                    role -> role.getRoleType() == RoleType.ADMIN
            ));
            assertTrue(roles.stream().anyMatch(
                    role -> role.getRoleType() == RoleType.SALES_MANAGER
            ));
            assertTrue(roles.stream().anyMatch(
                    role -> role.getRoleType() == RoleType.INSTALLMENT_SPECIALIST
            ));
        }
    }

    @Test
    void shouldFindRoleById() {
        try (DatabaseManager databaseManager = createDatabaseManager()) {
            RoleDaoImpl roleDao = createDao(databaseManager);

            Role admin = roleDao.findByType(RoleType.ADMIN)
                    .orElseThrow();

            Optional<Role> result = roleDao.findById(admin.getRoleId());

            assertTrue(result.isPresent());
            assertEquals(RoleType.ADMIN, result.get().getRoleType());
        }
    }

    @Test
    void shouldReturnEmptyWhenRoleDoesNotExist() {
        try (DatabaseManager databaseManager = createDatabaseManager()) {
            RoleDaoImpl roleDao = createDao(databaseManager);

            Optional<Role> result = roleDao.findById(999999L);

            assertTrue(result.isEmpty());
        }
    }

    @Test
    void shouldFindRoleByType() {
        try (DatabaseManager databaseManager = createDatabaseManager()) {
            RoleDaoImpl roleDao = createDao(databaseManager);

            Optional<Role> result =
                    roleDao.findByType(RoleType.INSTALLMENT_SPECIALIST);

            assertTrue(result.isPresent());
            assertEquals(
                    "Специалист по рассрочке",
                    result.get().getDescription()
            );
        }
    }

    @Test
    void shouldRejectNullRoleType() {
        try (DatabaseManager databaseManager = createDatabaseManager()) {
            RoleDaoImpl roleDao = createDao(databaseManager);

            assertThrows(
                    NullPointerException.class,
                    () -> roleDao.findByType(null)
            );
        }
    }

    @Test
    void shouldRejectInvalidRoleId() {
        try (DatabaseManager databaseManager = createDatabaseManager()) {
            RoleDaoImpl roleDao = createDao(databaseManager);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> roleDao.findById(0L)
            );
        }
    }

    private long countRoles(DatabaseManager databaseManager) {
        String sql = "SELECT COUNT(*) FROM roles";

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            if (resultSet.next()) {
                return resultSet.getLong(1);
            }

            throw new AssertionError(
                    "Не удалось получить количество ролей"
            );

        } catch (SQLException exception) {
            throw new AssertionError(
                    "Ошибка подсчёта ролей",
                    exception
            );
        }
    }
}
