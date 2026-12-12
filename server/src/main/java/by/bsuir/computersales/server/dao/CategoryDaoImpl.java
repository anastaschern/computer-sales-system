
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.ProductType;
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
 * JDBC-реализация доступа к данным о категориях товаров.
 */
public class CategoryDaoImpl implements CategoryDao {

    private static final String FIND_ALL_SQL = """
            SELECT category_id,
                   category_name,
                   description,
                   product_type
            FROM categories
            ORDER BY category_id
            """;

    private static final String FIND_BY_ID_SQL = """
            SELECT category_id,
                   category_name,
                   description,
                   product_type
            FROM categories
            WHERE category_id = ?
            """;

    private static final String CREATE_SQL = """
            INSERT INTO categories (
                category_name,
                description,
                product_type
            )
            VALUES (?, ?, ?)
            RETURNING category_id
            """;

    private static final String UPDATE_SQL = """
            UPDATE categories
            SET category_name = ?,
                description = ?,
                product_type = ?
            WHERE category_id = ?
            """;

    private final DatabaseManager databaseManager;

    public CategoryDaoImpl(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(
                databaseManager,
                "Менеджер базы данных не должен быть null"
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Category> findAll() {
        List<Category> categories = new ArrayList<>();

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(FIND_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                categories.add(mapRow(resultSet));
            }

            return categories;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось получить список категорий",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Category> findById(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор категории должен быть положительным"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(FIND_BY_ID_SQL)) {

            statement.setLong(1, categoryId);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }

                return Optional.empty();
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось найти категорию по идентификатору",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Long create(Category category) {
        Objects.requireNonNull(
                category,
                "Категория не должна быть null"
        );

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(CREATE_SQL)) {

            setCategoryParameters(statement, category);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getLong("category_id");
                }

                throw new DataAccessException(
                        "Не удалось получить идентификатор созданной категории",
                        new SQLException("INSERT не вернул идентификатор категории")
                );
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось создать категорию",
                    exception
            );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean update(Category category) {
        Objects.requireNonNull(
                category,
                "Категория не должна быть null"
        );

        if (category.getCategoryId() == null
                || category.getCategoryId() <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор категории должен быть положительным"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(UPDATE_SQL)) {

            setCategoryParameters(statement, category);
            statement.setLong(4, category.getCategoryId());

            return statement.executeUpdate() > 0;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось обновить категорию",
                    exception
            );
        }
    }

    /**
     * Устанавливает параметры категории для SQL-запроса.
     */
    private void setCategoryParameters(
            PreparedStatement statement,
            Category category
    ) throws SQLException {

        if (category.getProductType() == null) {
            throw new IllegalArgumentException(
                    "Тип товара в категории не должен быть null"
            );
        }

        statement.setString(1, category.getCategoryName());
        statement.setString(2, category.getDescription());
        statement.setString(3, category.getProductType().name());
    }

    /**
     * Преобразует строку результата SQL-запроса в объект Category.
     */
    private Category mapRow(ResultSet resultSet) throws SQLException {
        return new Category(
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                resultSet.getString("description"),
                ProductType.valueOf(resultSet.getString("product_type"))
        );
    }
}
