
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Role;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.exception.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC-реализация доступа к данным о пользователях системы.
 */
public class UserDaoImpl implements UserDao {

    /**
     * SQL-запрос для получения всех пользователей вместе с их ролями.
     */
    private static final String FIND_ALL_SQL = """
            SELECT u.user_id,
                   u.login,
                   u.is_active,
                   u.created_at,
                   r.role_id,
                   r.role_name,
                   r.description
            FROM users u
            JOIN roles r ON u.role_id = r.role_id
            ORDER BY u.user_id
            """;

    /**
     * SQL-запрос для поиска пользователя по идентификатору.
     */
    private static final String FIND_BY_ID_SQL = """
            SELECT u.user_id,
                   u.login,
                   u.is_active,
                   u.created_at,
                   r.role_id,
                   r.role_name,
                   r.description
            FROM users u
            JOIN roles r ON u.role_id = r.role_id
            WHERE u.user_id = ?
            """;

    /**
     * SQL-запрос для поиска пользователя по логину.
     */
    private static final String FIND_BY_LOGIN_SQL = """
            SELECT u.user_id,
                   u.login,
                   u.is_active,
                   u.created_at,
                   r.role_id,
                   r.role_name,
                   r.description
            FROM users u
            JOIN roles r ON u.role_id = r.role_id
            WHERE u.login = ?
            """;

    /**
     * SQL-запрос для получения пользователя и хеша его пароля.
     * Используется только при авторизации.
     */
    private static final String FIND_CREDENTIALS_BY_LOGIN_SQL = """
            SELECT u.user_id,
                   u.login,
                   u.password_hash,
                   u.is_active,
                   u.created_at,
                   r.role_id,
                   r.role_name,
                   r.description
            FROM users u
            JOIN roles r ON u.role_id = r.role_id
            WHERE u.login = ?
            """;
    /**
     * SQL-запрос для создания пользователя.
     */
    private static final String CREATE_SQL = """
            INSERT INTO users (login, password_hash, role_id)
            SELECT ?, ?, role_id
            FROM roles
            WHERE role_name = ?
            RETURNING user_id
            """;

    /**
     * SQL-запрос для изменения пользователя.
     * Если новый пароль не передан, прежний хеш сохраняется.
     */
    private static final String UPDATE_SQL = """
            UPDATE users
            SET login = ?,
                role_id = (
                    SELECT role_id
                    FROM roles
                    WHERE role_name = ?
                ),
                password_hash = COALESCE(?, password_hash)
            WHERE user_id = ?
              AND is_active = TRUE
            """;

    /**
     * SQL-запрос для блокировки пользователя.
     */
    private static final String BLOCK_SQL = """
            UPDATE users
            SET is_active = FALSE
            WHERE user_id = ?
              AND is_active = TRUE
            """;
    private final DatabaseManager databaseManager;

    /**
     * Создаёт DAO пользователей.
     *
     * @param databaseManager менеджер подключений к базе данных
     */
    public UserDaoImpl(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(
                databaseManager,
                "Менеджер базы данных не должен быть null"
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<User> findAll() {
        List<User> users = new ArrayList<>();

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                users.add(mapRow(resultSet));
            }

            return users;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось получить список пользователей",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<User> findById(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор пользователя должен быть положительным"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_BY_ID_SQL)) {

            statement.setLong(1, userId);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }

                return Optional.empty();
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось найти пользователя по идентификатору",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<User> findByLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException(
                    "Логин пользователя не должен быть пустым"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_BY_LOGIN_SQL)) {

            statement.setString(1, login);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }

                return Optional.empty();
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось найти пользователя по логину",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<UserCredentials> findCredentialsByLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException(
                    "Логин пользователя не должен быть пустым"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(FIND_CREDENTIALS_BY_LOGIN_SQL)) {

            statement.setString(1, login);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    User user = mapRow(resultSet);
                    String passwordHash = resultSet.getString("password_hash");

                    return Optional.of(
                            new UserCredentials(user, passwordHash)
                    );
                }

                return Optional.empty();
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось получить учётные данные пользователя",
                    exception
            );
        }
    }
    /**
     * {@inheritDoc}
     */
    @Override
    public Long create(String login, String passwordHash, RoleType roleType) {
        Objects.requireNonNull(login, "Логин не должен быть null");
        Objects.requireNonNull(passwordHash, "Хеш пароля не должен быть null");
        Objects.requireNonNull(roleType, "Роль не должна быть null");

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(CREATE_SQL)) {

            statement.setString(1, login);
            statement.setString(2, passwordHash);
            statement.setString(3, roleType.name());

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getLong("user_id");
                }

                throw new DataAccessException(
                        "Не удалось создать пользователя: роль не найдена",
                        new SQLException("Роль " + roleType + " не найдена")
                );
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось создать пользователя",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean update(User user, String passwordHash) {
        Objects.requireNonNull(user, "Пользователь не должен быть null");
        Objects.requireNonNull(user.getUserId(), "ID пользователя не должен быть null");
        Objects.requireNonNull(user.getLogin(), "Логин не должен быть null");
        Objects.requireNonNull(user.getRole(), "Роль пользователя не должна быть null");

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(UPDATE_SQL)) {

            statement.setString(1, user.getLogin());
            statement.setString(2, user.getRole().getRoleType().name());
            statement.setString(3, passwordHash);
            statement.setLong(4, user.getUserId());

            return statement.executeUpdate() > 0;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось обновить пользователя",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean block(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор пользователя должен быть положительным"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(BLOCK_SQL)) {

            statement.setLong(1, userId);

            return statement.executeUpdate() > 0;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось заблокировать пользователя",
                    exception
            );
        }
    }
    /**
     * Преобразует текущую строку результата SQL-запроса в объект User.
     *
     * @param resultSet результат SQL-запроса
     * @return объект пользователя
     * @throws SQLException при ошибке чтения данных
     */
    private User mapRow(ResultSet resultSet) throws SQLException {
        Role role = new Role(
                resultSet.getLong("role_id"),
                RoleType.valueOf(resultSet.getString("role_name")),
                resultSet.getString("description")
        );

        return new User(
                resultSet.getLong("user_id"),
                resultSet.getString("login"),
                role,
                resultSet.getBoolean("is_active"),
                resultSet.getTimestamp("created_at").toLocalDateTime()
        );
    }
}
