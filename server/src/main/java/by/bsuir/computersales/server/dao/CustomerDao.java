
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Customer;

import java.util.List;
import java.util.Optional;

/**
 * Интерфейс доступа к данным о покупателях.
 */
public interface CustomerDao {

    /**
     * Получает список всех покупателей.
     */
    List<Customer> findAll();

    /**
     * Находит покупателя по идентификатору.
     */
    Optional<Customer> findById(Long customerId);

    /**
     * Создаёт нового покупателя.
     *
     * @return идентификатор созданного покупателя
     */
    Long create(Customer customer);

    /**
     * Обновляет сведения о покупателе.
     *
     * @return true, если запись была обновлена
     */
    boolean update(Customer customer);
}
