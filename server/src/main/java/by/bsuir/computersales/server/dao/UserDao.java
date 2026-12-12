package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;

import java.util.List;
import java.util.Optional;

/**
 * Интерфейс доступа к данным о пользователях системы.
 */
public interface UserDao {

    /**
     * Получает список всех пользователей.
     *
     * @return список пользователей
     */
    List<User> findAll();

    /**
     * Находит пользователя по идентификатору.
     *
     * @param userId идентификатор пользователя
     * @return найденный пользователь или пустой Optional
     */
    Optional<User> findById(Long userId);

    /**
     * Находит пользователя по логину.
     *
     * @param login логин пользователя
     * @return найденный пользователь или пустой Optional
     */
    Optional<User> findByLogin(String login);

    /**
     * Находит пользователя и хеш его пароля по логину.
     *
     * Хеш используется только сервером при авторизации.
     *
     * @param login логин пользователя
     * @return учётные данные или пустой Optional
     */
    Optional<UserCredentials> findCredentialsByLogin(String login);

    /**
     * Создаёт пользователя.
     *
     * @param login логин
     * @param passwordHash хеш пароля
     * @param roleType роль
     * @return идентификатор созданного пользователя
     */
    default Long create(String login, String passwordHash, RoleType roleType) {
        throw new UnsupportedOperationException(
                "Создание пользователей не поддерживается этой реализацией DAO"
        );
    }

    /**
     * Изменяет данные пользователя.
     *
     * @param user пользователь с обновлёнными данными
     * @param passwordHash новый хеш пароля или null, если пароль не меняется
     * @return true, если пользователь обновлён
     */
    default boolean update(User user, String passwordHash) {
        throw new UnsupportedOperationException(
                "Изменение пользователей не поддерживается этой реализацией DAO"
        );
    }

    /**
     * Блокирует пользователя.
     *
     * @param userId идентификатор пользователя
     * @return true, если пользователь заблокирован
     */
    default boolean block(Long userId) {
        throw new UnsupportedOperationException(
                "Блокировка пользователей не поддерживается этой реализацией DAO"
        );
    }
}
