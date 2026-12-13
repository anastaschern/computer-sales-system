package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.CreateProductData;
import by.bsuir.computersales.common.dto.UpdateProductData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.common.model.ProductType;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Окно просмотра и управления товарами.
 */
public class ProductEditDialog extends Dialog<Void> {

    private static final int MAX_MANUFACTURER_LENGTH = 100;
    private static final int MAX_MODEL_LENGTH = 100;
    private static final int MAX_PRODUCT_NAME_LENGTH = 200;

    private final ClientAuthService authService;

    private final ObservableList<Product> products =
            FXCollections.observableArrayList();

    private final FilteredList<Product> filteredProducts =
            new FilteredList<>(products);

    private final ObservableList<Category> categories =
            FXCollections.observableArrayList();

    private final TableView<Product> productTable =
            new TableView<>();

    private final TextField searchField = new TextField();

    private final Button refreshButton = new Button("Обновить");
    private final Button categoryButton =
            new Button("Управление категориями");
    private final Button createButton = new Button("Добавить товар");
    private final Button editButton = new Button("Изменить");
    private final Button deactivateButton = new Button("Деактивировать");

    private final Label statusLabel =
            new Label("Загрузка каталога товаров...");

    public ProductEditDialog(ClientAuthService authService) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не может быть null."
            );
        }

        this.authService = authService;

        setTitle("Управление товарами");
        setHeaderText("Создание, изменение и деактивация товаров");

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(1100, 650);

        createTable();
        createContent();
        configureActions();

        setOnShown(event -> loadCatalog());
    }

    private void createTable() {
        TableColumn<Product, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getProductId()));

        TableColumn<Product, String> nameColumn =
                new TableColumn<>("Название");

        nameColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getProductName()));

        TableColumn<Product, String> manufacturerColumn =
                new TableColumn<>("Производитель");

        manufacturerColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getManufacturer()));

        TableColumn<Product, String> modelColumn =
                new TableColumn<>("Модель");

        modelColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getModel()));

        TableColumn<Product, String> typeColumn =
                new TableColumn<>("Тип");

        typeColumn.setCellValueFactory(cell ->
                textValue(productTypeLabel(
                        cell.getValue().getProductType()
                )));

        TableColumn<Product, String> categoryColumn =
                new TableColumn<>("Категория");

        categoryColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getCategory() == null
                        ? ""
                        : cell.getValue().getCategory().getCategoryName()));

        TableColumn<Product, String> priceColumn =
                new TableColumn<>("Цена");

        priceColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getPrice()));

        TableColumn<Product, String> quantityColumn =
                new TableColumn<>("На складе");

        quantityColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getStockQuantity()));

        TableColumn<Product, String> activeColumn =
                new TableColumn<>("Состояние");

        activeColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().isActive()
                        ? "Активен"
                        : "Деактивирован"));

        productTable.getColumns().addAll(
                idColumn,
                nameColumn,
                manufacturerColumn,
                modelColumn,
                typeColumn,
                categoryColumn,
                priceColumn,
                quantityColumn,
                activeColumn
        );

        productTable.setItems(filteredProducts);

        productTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        productTable.setPlaceholder(
                new Label("Товары не найдены.")
        );
    }

    private void createContent() {
        searchField.setPromptText(
                "Поиск по названию, производителю, модели или категории..."
        );

        HBox toolbar = new HBox(
                10,
                refreshButton,
                categoryButton,
                createButton,
                editButton,
                deactivateButton
        );
        VBox content = new VBox(
                12,
                searchField,
                toolbar,
                productTable,
                statusLabel
        );

        content.setPadding(new Insets(10));

        VBox.setVgrow(productTable, Priority.ALWAYS);

        getDialogPane().setContent(content);
    }

    private void configureActions() {
        refreshButton.setOnAction(event -> loadCatalog());
        categoryButton.setOnAction(event ->
                openCategoryManagementDialog()
        );
        createButton.setOnAction(event ->
                openProductForm(null)
        );

        editButton.setOnAction(event ->
                openProductForm(
                        productTable.getSelectionModel().getSelectedItem()
                )
        );

        deactivateButton.setOnAction(event ->
                deactivateSelectedProduct()
        );

        productTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) ->
                        updateSelectionActions()
                );

        searchField.textProperty().addListener(
                (observable, oldValue, newValue) ->
                        filterProducts(newValue)
        );

        updateSelectionActions();
    }


    private void openCategoryManagementDialog() {
        CategoryDialog dialog = new CategoryDialog(authService);

        dialog.initOwner(getDialogPane().getScene().getWindow());
        dialog.showAndWait();

        // Обновляем товары и категории после закрытия окна.
        loadCatalog();
    }
    private void filterProducts(String query) {
        String normalized = query == null
                ? ""
                : query.trim().toLowerCase(Locale.ROOT);

        filteredProducts.setPredicate(product -> {
            if (normalized.isEmpty()) {
                return true;
            }

            String categoryName = product.getCategory() == null
                    ? ""
                    : product.getCategory().getCategoryName();

            return contains(product.getProductName(), normalized)
                    || contains(product.getManufacturer(), normalized)
                    || contains(product.getModel(), normalized)
                    || contains(categoryName, normalized);
        });
    }

    private boolean contains(String value, String query) {
        return value != null
                && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private void loadCatalog() {
        setBusy(true);
        statusLabel.setText("Загрузка товаров и категорий...");

        Task<CatalogData> task = new Task<>() {
            @Override
            protected CatalogData call() throws Exception {
                Response productsResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_PRODUCTS,
                                null
                        );

                checkSuccess(productsResponse);

                Response categoriesResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_CATEGORIES,
                                null
                        );

                checkSuccess(categoriesResponse);

                return new CatalogData(
                        convertProducts(productsResponse),
                        convertCategories(categoriesResponse)
                );
            }
        };

        task.setOnSucceeded(event -> {
            CatalogData data = task.getValue();

            products.setAll(data.products());
            categories.setAll(data.categories());

            setBusy(false);

            statusLabel.setText(
                    "Загружено товаров: " + products.size()
                            + "; категорий: " + categories.size()
            );
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText("Ошибка загрузки каталога.");

            showError(error == null
                    ? "Не удалось загрузить каталог."
                    : error.getMessage());
        });

        Thread thread = new Thread(task, "product-catalog-load-thread");
        thread.setDaemon(true);
        thread.start();
    }

    private List<Product> convertProducts(Response response) {
        if (!(response.getPayload() instanceof List<?> received)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный список товаров."
            );
        }

        List<Product> result = new ArrayList<>();

        for (Object item : received) {
            if (!(item instanceof Product product)) {
                throw new IllegalStateException(
                        "Получен объект неизвестного типа вместо товара."
                );
            }

            result.add(product);
        }

        return result;
    }

    private List<Category> convertCategories(Response response) {
        if (!(response.getPayload() instanceof List<?> received)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный список категорий."
            );
        }

        List<Category> result = new ArrayList<>();

        for (Object item : received) {
            if (!(item instanceof Category category)) {
                throw new IllegalStateException(
                        "Получен объект неизвестного типа вместо категории."
                );
            }

            result.add(category);
        }

        return result;
    }

    private void openProductForm(Product selectedProduct) {
        if (categories.isEmpty()) {
            showError(
                    "Сначала необходимо создать хотя бы одну категорию товаров."
            );
            return;
        }

        boolean editing = selectedProduct != null;

        Dialog<ProductFormData> dialog = new Dialog<>();

        dialog.setTitle(editing
                ? "Редактирование товара"
                : "Новый товар");

        dialog.setHeaderText(editing
                ? "Изменение характеристик товара"
                : "Добавление товара в каталог");

        ButtonType saveButtonType = new ButtonType(
                editing ? "Сохранить" : "Создать",
                ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
                saveButtonType,
                ButtonType.CANCEL
        );

        ComboBox<Category> categoryBox =
                new ComboBox<>(categories);

        categoryBox.setPromptText("Выберите категорию");
        categoryBox.setMaxWidth(Double.MAX_VALUE);

        TextField manufacturerField = new TextField();
        manufacturerField.setPromptText("До 100 символов");

        TextField modelField = new TextField();
        modelField.setPromptText("До 100 символов");

        TextField nameField = new TextField();
        nameField.setPromptText("До 200 символов");

        TextArea specificationArea = new TextArea();
        specificationArea.setPromptText("Дополнительные характеристики");
        specificationArea.setPrefRowCount(3);
        specificationArea.setWrapText(true);

        TextField priceField = new TextField();
        priceField.setPromptText("Например, 2500.00");

        TextField quantityField = new TextField();
        quantityField.setPromptText("Целое неотрицательное число");

        if (editing) {
            categoryBox.setValue(
                    findCategory(selectedProduct.getCategory())
            );
            manufacturerField.setText(selectedProduct.getManufacturer());
            modelField.setText(selectedProduct.getModel());
            nameField.setText(selectedProduct.getProductName());
            specificationArea.setText(
                    selectedProduct.getSpecification()
            );
            priceField.setText(
                    selectedProduct.getPrice() == null
                            ? ""
                            : selectedProduct.getPrice().toPlainString()
            );
            quantityField.setText(
                    String.valueOf(selectedProduct.getStockQuantity())
            );
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(15));

        grid.addRow(0, new Label("Категория:"), categoryBox);
        grid.addRow(1, new Label("Производитель:"), manufacturerField);
        grid.addRow(2, new Label("Модель:"), modelField);
        grid.addRow(3, new Label("Название:"), nameField);
        grid.addRow(4, new Label("Характеристики:"), specificationArea);
        grid.addRow(5, new Label("Цена:"), priceField);
        grid.addRow(6, new Label("Количество:"), quantityField);

        GridPane.setHgrow(categoryBox, Priority.ALWAYS);
        GridPane.setHgrow(manufacturerField, Priority.ALWAYS);
        GridPane.setHgrow(modelField, Priority.ALWAYS);
        GridPane.setHgrow(nameField, Priority.ALWAYS);
        GridPane.setHgrow(specificationArea, Priority.ALWAYS);
        GridPane.setHgrow(priceField, Priority.ALWAYS);
        GridPane.setHgrow(quantityField, Priority.ALWAYS);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(button -> {
            if (button != saveButtonType) {
                return null;
            }

            try {
                if (categoryBox.getValue() == null) {
                    throw new IllegalArgumentException(
                            "Выберите категорию товара."
                    );
                }
                return new ProductFormData(
                        categoryBox.getValue(),
                        validateRequired(
                                manufacturerField.getText(),
                                MAX_MANUFACTURER_LENGTH,
                                "Производитель"
                        ),
                        validateRequired(
                                modelField.getText(),
                                MAX_MODEL_LENGTH,
                                "Модель"
                        ),
                        validateRequired(
                                nameField.getText(),
                                MAX_PRODUCT_NAME_LENGTH,
                                "Название товара"
                        ),
                        normalizeOptional(specificationArea.getText()),
                        parsePrice(priceField.getText()),
                        parseQuantity(quantityField.getText())
                );
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
                return null;
            }
        });

        Optional<ProductFormData> result = dialog.showAndWait();

        result.ifPresent(data ->
                saveProduct(selectedProduct, data)
        );
    }

    private Category findCategory(Category selectedCategory) {
        if (selectedCategory == null) {
            return null;
        }

        return categories.stream()
                .filter(category -> category.getCategoryId()
                        .equals(selectedCategory.getCategoryId()))
                .findFirst()
                .orElse(null);
    }

    private String validateRequired(
            String value,
            int maxLength,
            String fieldName
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Заполните поле «" + fieldName + "»."
            );
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(
                    "Поле «" + fieldName + "» не должно превышать "
                            + maxLength + " символов."
            );
        }

        return normalized;
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }

    private BigDecimal parsePrice(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Укажите цену товара."
            );
        }

        try {
            BigDecimal price = new BigDecimal(
                    value.trim().replace(',', '.')
            );

            if (price.signum() < 0) {
                throw new IllegalArgumentException(
                        "Цена не может быть отрицательной."
                );
            }

            BigDecimal normalized = price.stripTrailingZeros();

            if (normalized.scale() > 2
                    || normalized.precision() > 12) {
                throw new IllegalArgumentException(
                        "Цена должна соответствовать формату DECIMAL(12,2)."
                );
            }

            return price.setScale(2);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Введите корректную цену, например 2500.00."
            );
        }
    }

    private int parseQuantity(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Укажите количество товара."
            );
        }

        try {
            int quantity = Integer.parseInt(value.trim());

            if (quantity < 0) {
                throw new IllegalArgumentException(
                        "Количество товара не может быть отрицательным."
                );
            }

            return quantity;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Количество должно быть целым неотрицательным числом."
            );
        }
    }

    private void saveProduct(
            Product selectedProduct,
            ProductFormData data
    ) {
        boolean editing = selectedProduct != null;

        setBusy(true);
        statusLabel.setText("Сохранение товара...");

        Task<Product> task = new Task<>() {
            @Override
            protected Product call() throws Exception {
                Response response;

                if (editing) {
                    UpdateProductData request =
                            new UpdateProductData(
                                    selectedProduct.getProductId(),
                                    data.category().getCategoryId(),
                                    data.manufacturer(),
                                    data.model(),
                                    data.productName(),
                                    data.specification(),
                                    data.price(),
                                    data.stockQuantity()
                            );

                    response = authService.sendAuthenticatedRequest(
                            RequestType.UPDATE_PRODUCT,
                            request
                    );
                } else {
                    CreateProductData request =
                            new CreateProductData(
                                    data.category().getCategoryId(),
                                    data.manufacturer(),
                                    data.model(),
                                    data.productName(),
                                    data.specification(),
                                    data.price(),
                                    data.stockQuantity()
                            );

                    response = authService.sendAuthenticatedRequest(
                            RequestType.CREATE_PRODUCT,
                            request
                    );
                }

                checkSuccess(response);

                if (!(response.getPayload() instanceof Product product)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректные данные товара."
                    );
                }

                return product;
            }
        };

        task.setOnSucceeded(event -> {
            setBusy(false);

            statusLabel.setText(editing
                    ? "Данные товара обновлены."
                    : "Товар успешно создан.");

            loadCatalog();
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText("Ошибка сохранения товара.");

            showError(error == null
                    ? "Не удалось сохранить товар."
                    : error.getMessage());
        });

        Thread thread = new Thread(task, "product-save-thread");
        thread.setDaemon(true);
        thread.start();
    }

    private void deactivateSelectedProduct() {
        Product selectedProduct =
                productTable.getSelectionModel().getSelectedItem();

        if (selectedProduct == null) {
            showError("Выберите товар для деактивации.");
            return;
        }

        if (!selectedProduct.isActive()) {
            showInformation("Этот товар уже деактивирован.");
            return;
        }

        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Деактивация товара");
        confirmation.setHeaderText("Деактивировать выбранный товар?");
        confirmation.setContentText(
                selectedProduct.getProductName()
                        + " — " + selectedProduct.getManufacturer()
                        + " " + selectedProduct.getModel()
        );

        Optional<ButtonType> answer = confirmation.showAndWait();

        if (answer.isEmpty()
                || answer.get() != ButtonType.OK) {
            return;
        }

        setBusy(true);
        statusLabel.setText("Деактивация товара...");

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.DEACTIVATE_PRODUCT,
                                selectedProduct.getProductId()
                        );

                checkSuccess(response);

                if (!(response.getPayload() instanceof Boolean result)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный результат деактивации."
                    );
                }

                return result;
            }
        };

        task.setOnSucceeded(event -> {
            setBusy(false);

            statusLabel.setText(task.getValue()
                    ? "Товар деактивирован."
                    : "Товар уже был деактивирован.");

            loadCatalog();
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText("Ошибка деактивации товара.");

            showError(error == null
                    ? "Не удалось деактивировать товар."
                    : error.getMessage());
        });

        Thread thread = new Thread(task, "product-deactivate-thread");
        thread.setDaemon(true);
        thread.start();
    }

    private void checkSuccess(Response response) {
        if (response == null) {
            throw new IllegalStateException(
                    "Сервер не вернул ответ."
            );
        }

        if (response.getStatus() != ResponseStatus.SUCCESS) {
            throw new IllegalStateException(response.getMessage());
        }
    }

    private void updateSelectionActions() {
        Product selected =
                productTable.getSelectionModel().getSelectedItem();

        boolean hasSelection = selected != null;

        editButton.setDisable(!hasSelection);
        deactivateButton.setDisable(
                !hasSelection || (selected != null && !selected.isActive())
        );
    }

    private void setBusy(boolean busy) {
        refreshButton.setDisable(busy);
        createButton.setDisable(busy);
        searchField.setDisable(busy);
        categoryButton.setDisable(busy);

        productTable.setDisable(busy);

        if (busy) {
            editButton.setDisable(true);
            deactivateButton.setDisable(true);
        } else {
            updateSelectionActions();
        }
    }

    private ReadOnlyStringWrapper textValue(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }

    private String productTypeLabel(ProductType type) {
        if (type == null) {
            return "";
        }

        return switch (type) {
            case LAPTOP -> "Ноутбук";
            case DESKTOP_COMPUTER -> "Настольный компьютер";
            case MONITOR -> "Монитор";
            case PERIPHERAL_DEVICE -> "Периферия";
        };
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка");
        alert.setHeaderText("Операция не выполнена");
        alert.setContentText(message == null
                ? "Произошла неизвестная ошибка."
                : message);
        alert.showAndWait();
    }

    private void showInformation(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Информация");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private record ProductFormData(
            Category category,
            String manufacturer,
            String model,
            String productName,
            String specification,
            BigDecimal price,
            int stockQuantity
    ) {
    }

    private record CatalogData(
            List<Product> products,
            List<Category> categories
    ) {
    }
}
