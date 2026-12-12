
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Customer;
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
 * JDBC-реализация доступа к данным о покупателях.
 */
public class CustomerDaoImpl implements CustomerDao {

    private static final String FIND_ALL_SQL = """
            SELECT customer_id,
                   full_name,
                   phone,
                   email,
                   document_reference
            FROM customers
            ORDER BY customer_id
            """;

    private static final String FIND_BY_ID_SQL = """
            SELECT customer_id,
                   full_name,
                   phone,
                   email,
                   document_reference
            FROM customers
            WHERE customer_id = ?
            """;

    private static final String CREATE_SQL = """
            INSERT INTO customers (
                full_name,
                phone,
                email,
                document_reference
            )
            VALUES (?, ?, ?, ?)
            RETURNING customer_id
            """;

    private static final String UPDATE_SQL = """
            UPDATE customers
            SET full_name = ?,
                phone = ?,
                email = ?,
                document_reference = ?
            WHERE customer_id = ?
            """;

    private final DatabaseManager databaseManager;

    public CustomerDaoImpl(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(
                databaseManager,
                "Менеджер базы данных не должен быть null"
        );
    }

    @Override
    public List<Customer> findAll() {
        List<Customer> customers = new ArrayList<>();

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(FIND_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                customers.add(mapRow(resultSet));
            }

            return customers;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось получить список покупателей",
                    exception
            );
        }
    }

    @Override
    public Optional<Customer> findById(Long customerId) {
        if (customerId == null || customerId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор покупателя должен быть положительным"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(FIND_BY_ID_SQL)) {

            statement.setLong(1, customerId);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }

                return Optional.empty();
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось найти покупателя по идентификатору",
                    exception
            );
        }
    }

    @Override
    public Long create(Customer customer) {
        Objects.requireNonNull(
                customer,
                "Покупатель не должен быть null"
        );

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(CREATE_SQL)) {

            setCustomerParameters(statement, customer);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException(
                            "База данных не вернула идентификатор покупателя"
                    );
                }

                return resultSet.getLong("customer_id");
            }

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось создать покупателя",
                    exception
            );
        }
    }

    @Override
    public boolean update(Customer customer) {
        Objects.requireNonNull(
                customer,
                "Покупатель не должен быть null"
        );

        if (customer.getCustomerId() == null
                || customer.getCustomerId() <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор покупателя должен быть положительным"
            );
        }

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(UPDATE_SQL)) {

            setCustomerParameters(statement, customer);
            statement.setLong(5, customer.getCustomerId());

            return statement.executeUpdate() > 0;

        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Не удалось обновить сведения о покупателе",
                    exception
            );
        }
    }

    private void setCustomerParameters(
            PreparedStatement statement,
            Customer customer
    ) throws SQLException {

        statement.setString(1, customer.getFullName());
        statement.setString(2, customer.getPhone());
        statement.setString(3, customer.getEmail());
        statement.setString(4, customer.getDocumentReference());
    }

    private Customer mapRow(ResultSet resultSet) throws SQLException {
        return new Customer(
                resultSet.getLong("customer_id"),
                resultSet.getString("full_name"),
                resultSet.getString("phone"),
                resultSet.getString("email"),
                resultSet.getString("document_reference")
        );
    }
}
