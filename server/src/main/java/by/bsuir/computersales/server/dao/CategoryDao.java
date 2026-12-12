
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.Category;

import java.util.List;
import java.util.Optional;

/**
 * Интерфейс доступа к данным о категориях товаров.
 */
public interface CategoryDao {

    /**
     * Получает список всех категорий.
     *
     * @return список категорий
     */
    List<Category> findAll();

    /**
     * Находит категорию по идентификатору.
     *
     * @param categoryId идентификатор категории
     * @return найденная категория или пустой Optional
     */
    Optional<Category> findById(Long categoryId);

    /**
     * Создаёт новую категорию.
     *
     * @param category категория
     * @return идентификатор созданной категории
     */
    Long create(Category category);

    /**
     * Обновляет сведения о категории.
     *
     * @param category категория с обновлёнными данными
     * @return true, если категория найдена и обновлена
     */
    boolean update(Category category);
}
