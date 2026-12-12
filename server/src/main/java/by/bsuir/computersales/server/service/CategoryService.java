
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateCategoryData;
import by.bsuir.computersales.common.dto.UpdateCategoryData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.server.dao.CategoryDao;
import by.bsuir.computersales.server.exception.NotFoundException;
import by.bsuir.computersales.server.exception.ValidationException;

import java.util.List;
import java.util.Objects;

/**
 * Сервис управления категориями товаров.
 *
 * Выполняет проверку входных данных и координирует
 * операции доступа к категориям.
 */
public class CategoryService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final CategoryDao categoryDao;

    public CategoryService(CategoryDao categoryDao) {
        this.categoryDao = Objects.requireNonNull(
                categoryDao,
                "DAO категорий не должен быть null"
        );
    }

    /**
     * Возвращает список всех категорий.
     */
    public List<Category> findAll() {
        return categoryDao.findAll();
    }

    /**
     * Возвращает категорию по идентификатору.
     */
    public Category findById(Long categoryId) {
        validateId(categoryId);

        return categoryDao.findById(categoryId)
                .orElseThrow(() -> new NotFoundException(
                        "Категория с идентификатором "
                                + categoryId + " не найдена"
                ));
    }

    /**
     * Создаёт новую категорию.
     */
    public Category createCategory(CreateCategoryData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные категории не должны быть null"
            );
        }

        Category category = new Category(
                null,
                validateName(data.categoryName()),
                validateDescription(data.description()),
                validateProductType(data.productType())
        );

        Long categoryId = categoryDao.create(category);
        category.setCategoryId(categoryId);

        return category;
    }

    /**
     * Изменяет существующую категорию.
     */
    public Category updateCategory(UpdateCategoryData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные категории не должны быть null"
            );
        }

        validateId(data.categoryId());

        Category category = new Category(
                data.categoryId(),
                validateName(data.categoryName()),
                validateDescription(data.description()),
                validateProductType(data.productType())
        );

        if (!categoryDao.update(category)) {
            throw new NotFoundException(
                    "Категория с идентификатором "
                            + data.categoryId() + " не найдена"
            );
        }

        return category;
    }

    private void validateId(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            throw new ValidationException(
                    "Идентификатор категории должен быть положительным"
            );
        }
    }

    private String validateName(String categoryName) {
        if (categoryName == null || categoryName.isBlank()) {
            throw new ValidationException(
                    "Название категории обязательно для заполнения"
            );
        }

        String normalized = categoryName.trim();

        if (normalized.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(
                    "Название категории не должно превышать 100 символов"
            );
        }

        return normalized;
    }

    private String validateDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }

        String normalized = description.trim();

        if (normalized.length() > MAX_DESCRIPTION_LENGTH) {
            throw new ValidationException(
                    "Описание категории не должно превышать 255 символов"
            );
        }

        return normalized;
    }

    private by.bsuir.computersales.common.model.ProductType validateProductType(
            by.bsuir.computersales.common.model.ProductType productType
    ) {
        if (productType == null) {
            throw new ValidationException(
                    "Тип товара в категории обязателен"
            );
        }

        return productType;
    }
}
