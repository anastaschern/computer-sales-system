
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Product;

import java.util.List;
import java.util.Optional;

/**
 * Интерфейс доступа к данным о товарах.
 */
public interface ProductDao {

    /**
     * Получает список всех товаров.
     *
     * @return список товаров
     */
    List<Product> findAll();

    /**
     * Находит товар по идентификатору.
     *
     * @param productId идентификатор товара
     * @return найденный товар или пустой Optional
     */
    Optional<Product> findById(Long productId);

    /**
     * Получает список активных товаров.
     *
     * @return список активных товаров
     */
    List<Product> findAllActive();

    /**
     * Создаёт новый товар.
     *
     * @param product товар
     * @return идентификатор созданного товара
     */
    Long create(Product product);

    /**
     * Обновляет сведения о товаре.
     *
     * @param product товар с обновлёнными данными
     * @return true, если товар найден и обновлён
     */
    boolean update(Product product);

    /**
     * Деактивирует товар без физического удаления.
     *
     * @param productId идентификатор товара
     * @return true, если товар найден и деактивирован
     */
    boolean deactivate(Long productId);
}
