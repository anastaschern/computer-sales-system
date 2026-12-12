
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateProductData;
import by.bsuir.computersales.common.dto.UpdateProductData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.server.dao.CategoryDao;
import by.bsuir.computersales.server.dao.ProductDao;
import by.bsuir.computersales.server.exception.NotFoundException;
import by.bsuir.computersales.server.exception.ValidationException;
import by.bsuir.computersales.server.factory.ProductFactory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Сервис управления товарами.
 *
 * Выполняет проверку входных данных, получение категорий
 * и координацию операций доступа к товарам.
 */
public class ProductService {

    private static final int MAX_MANUFACTURER_LENGTH = 100;
    private static final int MAX_MODEL_LENGTH = 100;
    private static final int MAX_PRODUCT_NAME_LENGTH = 200;

    private static final int MAX_PRICE_PRECISION = 12;
    private static final int MAX_PRICE_SCALE = 2;

    private final ProductDao productDao;
    private final CategoryDao categoryDao;
    private final ProductFactory productFactory;

    public ProductService(
            ProductDao productDao,
            CategoryDao categoryDao,
            ProductFactory productFactory
    ) {
        this.productDao = Objects.requireNonNull(
                productDao,
                "DAO товаров не должен быть null"
        );
        this.categoryDao = Objects.requireNonNull(
                categoryDao,
                "DAO категорий не должен быть null"
        );
        this.productFactory = Objects.requireNonNull(
                productFactory,
                "Фабрика товаров не должна быть null"
        );
    }

    /**
     * Возвращает список всех товаров.
     */
    public List<Product> findAll() {
        return productDao.findAll();
    }

    /**
     * Возвращает товар по идентификатору.
     */
    public Product findById(Long productId) {
        validateId(productId, "товара");

        return productDao.findById(productId)
                .orElseThrow(() -> new NotFoundException(
                        "Товар с идентификатором "
                                + productId + " не найден"
                ));
    }

    /**
     * Создаёт новый товар.
     */
    public Product createProduct(CreateProductData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные товара не должны быть null"
            );
        }

        Category category = findCategory(data.categoryId());

        Product product = productFactory.createProduct(
                null,
                category,
                validateRequired(
                        data.manufacturer(),
                        MAX_MANUFACTURER_LENGTH,
                        "Производитель"
                ),
                validateRequired(
                        data.model(),
                        MAX_MODEL_LENGTH,
                        "Модель"
                ),
                validateRequired(
                        data.productName(),
                        MAX_PRODUCT_NAME_LENGTH,
                        "Название товара"
                ),
                validateOptional(data.specification()),
                validatePrice(data.price()),
                validateStockQuantity(data.stockQuantity()),
                true
        );

        Long productId = productDao.create(product);
        product.setProductId(productId);

        return product;
    }

    /**
     * Изменяет существующий товар.
     */
    public Product updateProduct(UpdateProductData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные товара не должны быть null"
            );
        }

        validateId(data.productId(), "товара");

        Product existingProduct = findById(data.productId());
        Category category = findCategory(data.categoryId());

        Product updatedProduct = productFactory.createProduct(
                data.productId(),
                category,
                validateRequired(
                        data.manufacturer(),
                        MAX_MANUFACTURER_LENGTH,
                        "Производитель"
                ),
                validateRequired(
                        data.model(),
                        MAX_MODEL_LENGTH,
                        "Модель"
                ),
                validateRequired(
                        data.productName(),
                        MAX_PRODUCT_NAME_LENGTH,
                        "Название товара"
                ),
                validateOptional(data.specification()),
                validatePrice(data.price()),
                validateStockQuantity(data.stockQuantity()),
                existingProduct.isActive()
        );

        if (!productDao.update(updatedProduct)) {
            throw new NotFoundException(
                    "Товар с идентификатором "
                            + data.productId() + " не найден"
            );
        }

        return updatedProduct;
    }

    /**
     * Деактивирует товар.
     *
     * Возвращает false, если товар уже деактивирован.
     */
    public boolean deactivateProduct(Long productId) {
        Product product = findById(productId);

        if (!product.isActive()) {
            return false;
        }

        return productDao.deactivate(productId);
    }

    private Category findCategory(Long categoryId) {
        validateId(categoryId, "категории");

        return categoryDao.findById(categoryId)
                .orElseThrow(() -> new NotFoundException(
                        "Категория с идентификатором "
                                + categoryId + " не найдена"
                ));
    }

    private void validateId(Long id, String entityName) {
        if (id == null || id <= 0) {
            throw new ValidationException(
                    "Идентификатор " + entityName
                            + " должен быть положительным"
            );
        }
    }

    private String validateRequired(
            String value,
            int maxLength,
            String fieldName
    ) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(
                    fieldName + " обязательно для заполнения"
            );
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new ValidationException(
                    fieldName + " не должно превышать "
                            + maxLength + " символов"
            );
        }

        return normalized;
    }

    private String validateOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private BigDecimal validatePrice(BigDecimal price) {
        if (price == null) {
            throw new ValidationException(
                    "Цена товара обязательна для заполнения"
            );
        }

        if (price.signum() < 0) {
            throw new ValidationException(
                    "Цена товара не может быть отрицательной"
            );
        }

        BigDecimal normalized = price.stripTrailingZeros();

        if (normalized.scale() > MAX_PRICE_SCALE
                || normalized.precision() > MAX_PRICE_PRECISION) {
            throw new ValidationException(
                    "Цена должна соответствовать формату DECIMAL(12,2)"
            );
        }

        return price.setScale(MAX_PRICE_SCALE);
    }

    private int validateStockQuantity(int stockQuantity) {
        if (stockQuantity < 0) {
            throw new ValidationException(
                    "Количество товара на складе не может быть отрицательным"
            );
        }

        return stockQuantity;
    }
}
