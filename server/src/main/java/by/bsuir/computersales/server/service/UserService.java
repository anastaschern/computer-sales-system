
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateUserData;
import by.bsuir.computersales.common.dto.UpdateUserData;
import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.util.ValidationUtils;
import by.bsuir.computersales.server.dao.RoleDao;
import by.bsuir.computersales.server.dao.UserDao;
import by.bsuir.computersales.server.exception.NotFoundException;
import by.bsuir.computersales.server.exception.ValidationException;
import by.bsuir.computersales.server.security.PasswordHasher;

import java.util.List;
import java.util.Objects;

/**
 * Сервис управления пользователями.
 *
 * Выполняет создание, получение, изменение и блокировку
 * пользователей, а также управление их активными сессиями.
 */
public class UserService {

    private final UserDao userDao;
    private final RoleDao roleDao;
    private final PasswordHasher passwordHasher;
    private final AuthService authService;

    public UserService(
            UserDao userDao,
            RoleDao roleDao,
            PasswordHasher passwordHasher,
            AuthService authService
    ) {
        this.userDao = Objects.requireNonNull(
                userDao,
                "DAO пользователей не должен быть null"
        );
        this.roleDao = Objects.requireNonNull(
                roleDao,
                "DAO ролей не должен быть null"
        );
        this.passwordHasher = Objects.requireNonNull(
                passwordHasher,
                "Средство хеширования паролей не должно быть null"
        );
        this.authService = Objects.requireNonNull(
                authService,
                "Сервис аутентификации не должен быть null"
        );
    }

    /**
     * Возвращает список пользователей.
     */
    public List<User> findAll() {
        return userDao.findAll();
    }

    /**
     * Возвращает пользователя по идентификатору.
     */
    public User findById(Long userId) {
        validateId(userId);

        return userDao.findById(userId)
                .orElseThrow(() -> new NotFoundException(
                        "Пользователь с идентификатором "
                                + userId + " не найден"
                ));
    }

    /**
     * Создаёт пользователя.
     */
    public User createUser(CreateUserData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные пользователя не должны быть null"
            );
        }

        String login = validateLogin(data.login());
        String password = validatePassword(data.password());
        findRole(data.role());

        String passwordHash = passwordHasher.hashPassword(password);

        Long userId = userDao.create(
                login,
                passwordHash,
                data.role()
        );

        return findById(userId);
    }

    /**
     * Обновляет логин, роль и при необходимости пароль пользователя.
     */
    public User updateUser(UpdateUserData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные пользователя не должны быть null"
            );
        }

        User existingUser = findById(data.userId());

        String login = validateLogin(data.login());
        Role role = findRole(data.role());

        String passwordHash = null;

        if (data.password() != null) {
            passwordHash = passwordHasher.hashPassword(
                    validatePassword(data.password())
            );
        }

        User updatedUser = new User(
                existingUser.getUserId(),
                login,
                role,
                existingUser.isActive(),
                existingUser.getCreatedAt()
        );

        if (!userDao.update(updatedUser, passwordHash)) {
            throw new NotFoundException(
                    "Не удалось обновить пользователя с идентификатором "
                            + data.userId()
            );
        }

        return findById(data.userId());
    }

    /**
     * Блокирует пользователя и завершает все его активные сессии.
     */
    public User blockUser(Long userId) {
        User user = findById(userId);

        if (!user.isActive()) {
            return user;
        }

        if (!userDao.block(userId)) {
            throw new NotFoundException(
                    "Не удалось заблокировать пользователя с идентификатором "
                            + userId
            );
        }

        authService.invalidateUserSessions(userId);

        return findById(userId);
    }

    private Role findRole(
            by.bsuir.computersales.common.model.RoleType roleType
    ) {
        if (roleType == null) {
            throw new ValidationException(
                    "Роль пользователя обязательна"
            );
        }

        return roleDao.findByType(roleType)
                .orElseThrow(() -> new NotFoundException(
                        "Роль " + roleType + " не найдена"
                ));
    }

    private String validateLogin(String login) {
        try {
            ValidationUtils.validateLogin(login);
            return login.trim();
        } catch (IllegalArgumentException exception) {
            throw new ValidationException(exception.getMessage());
        }
    }

    private String validatePassword(String password) {
        try {
            ValidationUtils.validatePassword(password);
            return password;
        } catch (IllegalArgumentException exception) {
            throw new ValidationException(exception.getMessage());
        }
    }

    private void validateId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new ValidationException(
                    "Идентификатор пользователя должен быть положительным"
            );
        }
    }
}
