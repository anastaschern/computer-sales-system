
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateUserData;
import by.bsuir.computersales.common.dto.UpdateUserData;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.dao.RoleDao;
import by.bsuir.computersales.server.dao.UserCredentials;
import by.bsuir.computersales.server.dao.UserDao;
import by.bsuir.computersales.server.exception.AuthenticationException;
import by.bsuir.computersales.server.exception.NotFoundException;
import by.bsuir.computersales.server.exception.ValidationException;
import by.bsuir.computersales.server.security.PasswordHasher;
import by.bsuir.computersales.server.security.SessionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceTest {

    private FakeUserDao userDao;
    private FakeRoleDao roleDao;
    private PasswordHasher passwordHasher;
    private AuthService authService;
    private SessionManager sessionManager;
    private UserService userService;

    private Role adminRole;
    private Role managerRole;

    @BeforeEach
    void setUp() {
        userDao = new FakeUserDao();
        roleDao = new FakeRoleDao();

        passwordHasher = new PasswordHasher();
        sessionManager = new SessionManager(3600);

        authService = new AuthService(
                userDao,
                passwordHasher,
                sessionManager
        );

        adminRole = new Role(
                1L,
                RoleType.ADMIN,
                "Администратор"
        );

        managerRole = new Role(
                2L,
                RoleType.SALES_MANAGER,
                "Менеджер по продажам"
        );

        roleDao.add(adminRole);
        roleDao.add(managerRole);

        userService = new UserService(
                userDao,
                roleDao,
                passwordHasher,
                authService
        );

        userDao.addUser(
                new User(
                        1L,
                        "admin",
                        adminRole,
                        true,
                        LocalDateTime.now()
                )
        );
    }

    @Test
    void findAllShouldReturnAllUsers() {
        userDao.addUser(
                new User(
                        2L,
                        "manager",
                        managerRole,
                        true,
                        LocalDateTime.now()
                )
        );

        List<User> users = userService.findAll();

        assertEquals(2, users.size());
    }

    @Test
    void findByIdShouldReturnExistingUser() {
        User user = userService.findById(1L);

        assertNotNull(user);
        assertEquals(1L, user.getUserId());
        assertEquals("admin", user.getLogin());
        assertEquals(RoleType.ADMIN, user.getRole().getRoleType());
    }

    @Test
    void findByIdShouldThrowWhenUserDoesNotExist() {
        assertThrows(
                NotFoundException.class,
                () -> userService.findById(999L)
        );
    }

    @Test
    void findByIdShouldRejectInvalidId() {
        assertThrows(
                ValidationException.class,
                () -> userService.findById(null)
        );

        assertThrows(
                ValidationException.class,
                () -> userService.findById(0L)
        );

        assertThrows(
                ValidationException.class,
                () -> userService.findById(-1L)
        );
    }

    @Test
    void createUserShouldSaveUserWithHashedPassword() {
        CreateUserData data = new CreateUserData(
                "new.user",
                "StrongPass123!",
                RoleType.ADMIN
        );

        User createdUser = userService.createUser(data);

        assertNotNull(createdUser);
        assertEquals(2L, createdUser.getUserId());
        assertEquals("new.user", createdUser.getLogin());
        assertEquals(RoleType.ADMIN, createdUser.getRole().getRoleType());
        assertTrue(createdUser.isActive());

        String storedHash = userDao.getPasswordHash(2L);

        assertNotNull(storedHash);
        assertNotEquals("StrongPass123!", storedHash);
        assertTrue(
                passwordHasher.verifyPassword(
                        "StrongPass123!",
                        storedHash
                )
        );
    }

    @Test
    void createUserShouldRejectNullData() {
        assertThrows(
                ValidationException.class,
                () -> userService.createUser(null)
        );
    }

    @Test
    void createUserShouldRejectMissingRole() {
        roleDao.remove(RoleType.ADMIN);

        CreateUserData data = new CreateUserData(
                "new.user",
                "StrongPass123!",
                RoleType.ADMIN
        );

        assertThrows(
                NotFoundException.class,
                () -> userService.createUser(data)
        );

        assertEquals(1, userDao.findAll().size());
    }

    @Test
    void updateUserShouldChangeLoginRoleAndPassword() {
        UpdateUserData data = new UpdateUserData(
                1L,
                "updated.admin",
                RoleType.SALES_MANAGER,
                "NewPassword123!"
        );

        User updatedUser = userService.updateUser(data);

        assertEquals("updated.admin", updatedUser.getLogin());
        assertEquals(
                RoleType.SALES_MANAGER,
                updatedUser.getRole().getRoleType()
        );

        String storedHash = userDao.getPasswordHash(1L);

        assertNotNull(storedHash);
        assertTrue(
                passwordHasher.verifyPassword(
                        "NewPassword123!",
                        storedHash
                )
        );
        assertFalse(
                passwordHasher.verifyPassword(
                        "OldPassword123!",
                        storedHash
                )
        );
    }

    @Test
    void updateUserShouldKeepOldPasswordWhenPasswordIsNull() {
        String oldHash = "existing-password-hash";
        userDao.setPasswordHash(1L, oldHash);

        UpdateUserData data = new UpdateUserData(
                1L,
                "renamed.admin",
                RoleType.ADMIN,
                null
        );

        User updatedUser = userService.updateUser(data);

        assertEquals("renamed.admin", updatedUser.getLogin());
        assertEquals(oldHash, userDao.getPasswordHash(1L));
    }

    @Test
    void updateUserShouldRejectNullData() {
        assertThrows(
                ValidationException.class,
                () -> userService.updateUser(null)
        );
    }

    @Test
    void updateUserShouldThrowWhenUserDoesNotExist() {
        UpdateUserData data = new UpdateUserData(
                999L,
                "updated.user",
                RoleType.ADMIN,
                null
        );

        assertThrows(
                NotFoundException.class,
                () -> userService.updateUser(data)
        );
    }

    @Test
    void updateUserShouldThrowWhenRoleDoesNotExist() {
        roleDao.remove(RoleType.SALES_MANAGER);

        UpdateUserData data = new UpdateUserData(
                1L,
                "updated.admin",
                RoleType.SALES_MANAGER,
                null
        );

        assertThrows(
                NotFoundException.class,
                () -> userService.updateUser(data)
        );
    }

    @Test
    void blockUserShouldDeactivateUserAndInvalidateSessions() {
        String firstToken = sessionManager.createSession(1L);
        String secondToken = sessionManager.createSession(1L);
        String otherUserToken = sessionManager.createSession(2L);

        userDao.addUser(
                new User(
                        2L,
                        "manager",
                        managerRole,
                        true,
                        LocalDateTime.now()
                )
        );

        User blockedUser = userService.blockUser(1L);

        assertFalse(blockedUser.isActive());
        assertEquals(1, sessionManager.getActiveSessionCount());

        assertThrows(
                AuthenticationException.class,
                () -> authService.getAuthenticatedUserId(firstToken)
        );

        assertThrows(
                AuthenticationException.class,
                () -> authService.getAuthenticatedUserId(secondToken)
        );

        assertEquals(
                2L,
                authService.getAuthenticatedUserId(otherUserToken)
        );
    }

    @Test
    void blockUserShouldReturnAlreadyBlockedUser() {
        User blockedUser = new User(
                2L,
                "blocked",
                adminRole,
                false,
                LocalDateTime.now()
        );

        userDao.addUser(blockedUser);

        String token = sessionManager.createSession(2L);

        User result = userService.blockUser(2L);

        assertFalse(result.isActive());

        // Повторная блокировка не должна удалять сессии повторно.
        assertEquals(
                2L,
                authService.getAuthenticatedUserId(token)
        );
    }

    @Test
    void blockUserShouldThrowWhenUserDoesNotExist() {
        assertThrows(
                NotFoundException.class,
                () -> userService.blockUser(999L)
        );
    }

    @Test
    void constructorShouldRejectNullDependencies() {
        assertThrows(
                NullPointerException.class,
                () -> new UserService(
                        null,
                        roleDao,
                        passwordHasher,
                        authService
                )
        );

        assertThrows(
                NullPointerException.class,
                () -> new UserService(
                        userDao,
                        null,
                        passwordHasher,
                        authService
                )
        );

        assertThrows(
                NullPointerException.class,
                () -> new UserService(
                        userDao,
                        roleDao,
                        null,
                        authService
                )
        );

        assertThrows(
                NullPointerException.class,
                () -> new UserService(
                        userDao,
                        roleDao,
                        passwordHasher,
                        null
                )
        );
    }

    private static class FakeUserDao implements UserDao {

        private final Map<Long, User> users = new java.util.HashMap<>();
        private final Map<Long, String> passwordHashes =
                new java.util.HashMap<>();

        private long nextId = 1L;

        void addUser(User user) {
            users.put(user.getUserId(), user);
            nextId = Math.max(nextId, user.getUserId() + 1);
        }

        void setPasswordHash(Long userId, String passwordHash) {
            passwordHashes.put(userId, passwordHash);
        }

        String getPasswordHash(Long userId) {
            return passwordHashes.get(userId);
        }

        @Override
        public List<User> findAll() {
            return new ArrayList<>(users.values());
        }

        @Override
        public Optional<User> findById(Long userId) {
            return Optional.ofNullable(users.get(userId));
        }

        @Override
        public Optional<User> findByLogin(String login) {
            return users.values()
                    .stream()
                    .filter(user -> user.getLogin().equals(login))
                    .findFirst();
        }

        @Override
        public Optional<UserCredentials> findCredentialsByLogin(String login) {
            return Optional.empty();
        }

        @Override
        public Long create(
                String login,
                String passwordHash,
                RoleType roleType
        ) {
            Long id = nextId++;

            User user = new User(
                    id,
                    login,
                    new Role(
                            roleType == RoleType.ADMIN ? 1L : 2L,
                            roleType,
                            roleType.name()
                    ),
                    true,
                    LocalDateTime.now()
            );

            users.put(id, user);
            passwordHashes.put(id, passwordHash);

            return id;
        }

        @Override
        public boolean update(User user, String passwordHash) {
            if (!users.containsKey(user.getUserId())) {
                return false;
            }

            users.put(user.getUserId(), user);

            if (passwordHash != null) {
                passwordHashes.put(user.getUserId(), passwordHash);
            }

            return true;
        }

        @Override
        public boolean block(Long userId) {
            User user = users.get(userId);

            if (user == null || !user.isActive()) {
                return false;
            }

            user.setActive(false);
            return true;
        }
    }

    private static class FakeRoleDao implements RoleDao {

        private final Map<RoleType, Role> roles =
                new EnumMap<>(RoleType.class);

        void add(Role role) {
            roles.put(role.getRoleType(), role);
        }

        void remove(RoleType roleType) {
            roles.remove(roleType);
        }

        @Override
        public List<Role> findAll() {
            return new ArrayList<>(roles.values());
        }

        @Override
        public Optional<Role> findById(Long roleId) {
            return roles.values()
                    .stream()
                    .filter(role -> role.getRoleId().equals(roleId))
                    .findFirst();
        }

        @Override
        public Optional<Role> findByType(RoleType roleType) {
            return Optional.ofNullable(roles.get(roleType));
        }
    }
}
