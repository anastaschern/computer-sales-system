
package by.bsuir.computersales.server.dao;

import by.bsuir.computersales.common.model.DesktopComputer;
import by.bsuir.computersales.common.model.Laptop;
import by.bsuir.computersales.common.model.Monitor;
import by.bsuir.computersales.common.model.PeripheralDevice;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.testutil.DatabaseTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ProductDaoImplTest {

    private static DatabaseManager databaseManager;

    private ProductDao productDao;

    @BeforeAll
    static void setUpDatabase() {
        databaseManager =
                DatabaseTestSupport.createDatabaseManagerOrSkip();
    }

    @AfterAll
    static void closeDatabase() {
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    @BeforeEach
    void setUp() {
        productDao = new ProductDaoImpl(databaseManager);
    }

    @Test
    void findAllShouldReturnAllSeededProducts() {
        List<Product> products = productDao.findAll();

        assertNotNull(products);
        assertTrue(products.size() >= 9);

        List<Long> expectedProductIds = List.of(
                1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L
        );

        List<Long> actualProductIds = products.stream()
                .map(Product::getProductId)
                .toList();

        assertTrue(
                actualProductIds.containsAll(expectedProductIds),
                "Все девять товаров из тестовых фикстур должны присутствовать"
        );
    }

    @Test
    void findAllShouldReturnAllProductTypes() {
        List<Product> products = productDao.findAll();

        assertTrue(products.stream().anyMatch(
                Laptop.class::isInstance
        ));

        assertTrue(products.stream().anyMatch(
                DesktopComputer.class::isInstance
        ));

        assertTrue(products.stream().anyMatch(
                Monitor.class::isInstance
        ));

        assertTrue(products.stream().anyMatch(
                PeripheralDevice.class::isInstance
        ));
    }

    @Test
    void findAllShouldReturnProductsWithRequiredData() {
        List<Product> products = productDao.findAll();

        assertFalse(products.isEmpty());

        for (Product product : products) {
            assertNotNull(product.getProductId());
            assertNotNull(product.getCategory());
            assertNotNull(product.getProductName());
            assertNotNull(product.getProductType());
            assertNotNull(product.getPrice());
            assertTrue(product.getPrice().signum() >= 0);
            assertTrue(product.getStockQuantity() >= 0);
        }
    }

    @Test
    void findByIdShouldReturnProductWhenProductExists() {
        List<Product> products = productDao.findAll();

        Long productId = products.get(0).getProductId();

        Optional<Product> result = productDao.findById(productId);

        assertTrue(result.isPresent());
        assertEquals(productId, result.get().getProductId());
    }

    @Test
    void findByIdShouldReturnEmptyWhenProductDoesNotExist() {
        Optional<Product> result = productDao.findById(999999L);

        assertTrue(result.isEmpty());
    }

    @Test
    void findByIdShouldRejectNullId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> productDao.findById(null)
        );
    }

    @Test
    void findByIdShouldRejectZeroId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> productDao.findById(0L)
        );
    }

    @Test
    void findByIdShouldRejectNegativeId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> productDao.findById(-1L)
        );
    }

    @Test
    void findByIdShouldReturnProductWithCorrectCategory() {
        List<Product> products = productDao.findAll();

        Product expected = products.get(0);

        Optional<Product> result =
                productDao.findById(expected.getProductId());

        assertTrue(result.isPresent());

        Product actual = result.get();

        assertEquals(
                expected.getCategory().getCategoryId(),
                actual.getCategory().getCategoryId()
        );

        assertEquals(
                expected.getProductType(),
                actual.getProductType()
        );
    }

    @Test
    void findAllActiveShouldReturnOnlyActiveProducts() {
        List<Product> activeProducts = productDao.findAllActive();

        assertTrue(activeProducts.stream().allMatch(Product::isActive));
    }

    @Test
    void findAllActiveShouldNotContainInactiveProducts() {
        List<Product> allProducts = productDao.findAll();
        List<Product> activeProducts = productDao.findAllActive();

        long expectedCount = allProducts.stream()
                .filter(Product::isActive)
                .count();

        assertEquals(expectedCount, activeProducts.size());
    }
}

