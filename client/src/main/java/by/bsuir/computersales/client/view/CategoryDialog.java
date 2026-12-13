package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.CreateCategoryData;
import by.bsuir.computersales.common.dto.UpdateCategoryData;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.common.model.ProductType;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.List;

/**
 * Окно просмотра, создания и изменения категорий товаров.
 */
public class CategoryDialog extends Dialog<Void> {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final ClientAuthService authService;

    private final ObservableList<Category> categories =
            FXCollections.observableArrayList();

    private final TableView<Category> categoryTable =
            new TableView<>();

    private final Button refreshButton = new Button("Обновить");
    private final Button createButton = new Button("Добавить категорию");
    private final Button editButton = new Button("Изменить");

    private final Label statusLabel =
            new Label("Загрузка категорий...");

    public CategoryDialog(ClientAuthService authService) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не может быть null."
            );
        }

        this.authService = authService;

        setTitle("Управление категориями");
        setHeaderText("Создание и изменение категорий товаров");

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(750, 480);

        createTable();
        createContent();
        configureActions();

        setOnShown(event -> loadCategories());
    }

    private void createTable() {
        TableColumn<Category, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getCategoryId()));

        TableColumn<Category, String> nameColumn =
                new TableColumn<>("Название");

        nameColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getCategoryName()));

        TableColumn<Category, String> typeColumn =
                new TableColumn<>("Тип товаров");

        typeColumn.setCellValueFactory(cell ->
                textValue(productTypeLabel(
                        cell.getValue().getProductType()
                )));

        TableColumn<Category, String> descriptionColumn =
                new TableColumn<>("Описание");

        descriptionColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getDescription()));

        categoryTable.getColumns().addAll(
                idColumn,
                nameColumn,
                typeColumn,
                descriptionColumn
        );

        categoryTable.setItems(categories);

        categoryTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        categoryTable.setPlaceholder(
                new Label("Категории не найдены.")
        );
    }

    private void createContent() {
        javafx.scene.layout.HBox toolbar =
                new javafx.scene.layout.HBox(
                        10,
                        refreshButton,
                        createButton,
                        editButton
                );

        VBox content = new VBox(
                12,
                toolbar,
                categoryTable,
                statusLabel
        );

        content.setPadding(new Insets(10));

        VBox.setVgrow(categoryTable, Priority.ALWAYS);

        getDialogPane().setContent(content);
    }

    private void configureActions() {
        refreshButton.setOnAction(event -> loadCategories());

        createButton.setOnAction(event ->
                openCategoryForm(null)
        );

        editButton.setOnAction(event ->
                openCategoryForm(
                        categoryTable.getSelectionModel().getSelectedItem()
                )
        );

        categoryTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) ->
                        updateSelectionActions()
                );

        updateSelectionActions();
    }

    private void openCategoryForm(Category selectedCategory) {
        boolean editing = selectedCategory != null;

        Dialog<CategoryFormData> dialog =
                new Dialog<>();

        dialog.setTitle(editing
                ? "Изменение категории"
                : "Создание категории");

        dialog.setHeaderText(editing
                ? "Измените данные категории"
                : "Введите данные новой категории");

        ButtonType saveButtonType = new ButtonType(
                editing ? "Сохранить" : "Создать",
                ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
                saveButtonType,
                ButtonType.CANCEL
        );

        TextField nameField = new TextField();
        nameField.setPromptText("До 100 символов");

        TextArea descriptionArea = new TextArea();
        descriptionArea.setPromptText("До 255 символов");
        descriptionArea.setWrapText(true);
        descriptionArea.setPrefRowCount(3);

        ComboBox<ProductType> typeBox =
                new ComboBox<>(
                        FXCollections.observableArrayList(
                                ProductType.values()
                        )
                );

        typeBox.setPromptText("Выберите тип товаров");
        typeBox.setMaxWidth(Double.MAX_VALUE);

        typeBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(ProductType type) {
                return productTypeLabel(type);
            }

            @Override
            public ProductType fromString(String value) {
                return null;
            }
        });

        if (editing) {
            nameField.setText(
                    selectedCategory.getCategoryName()
            );

            descriptionArea.setText(
                    selectedCategory.getDescription() == null
                            ? ""
                            : selectedCategory.getDescription()
            );

            typeBox.setValue(
                    selectedCategory.getProductType()
            );
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(12);
        grid.setPadding(new Insets(15));

        grid.addRow(0, new Label("Название:"), nameField);
        grid.addRow(1, new Label("Описание:"), descriptionArea);
        grid.addRow(2, new Label("Тип товаров:"), typeBox);

        GridPane.setHgrow(nameField, Priority.ALWAYS);
        GridPane.setHgrow(descriptionArea, Priority.ALWAYS);
        GridPane.setHgrow(typeBox, Priority.ALWAYS);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(button -> {
            if (button != saveButtonType) {
                return null;
            }

            try {
                String name = validateName(nameField.getText());

                String description =
                        validateDescription(descriptionArea.getText());

                ProductType type = typeBox.getValue();

                if (type == null) {
                    throw new IllegalArgumentException(
                            "Выберите тип товаров."
                    );
                }

                return new CategoryFormData(
                        name,
                        description,
                        type
                );
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
                return null;
            }
        });

        dialog.showAndWait().ifPresent(data ->
                saveCategory(selectedCategory, data)
        );
    }

    private String validateName(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Укажите название категории."
            );
        }

        String result = value.trim();

        if (result.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "Название категории не должно превышать "
                            + MAX_NAME_LENGTH + " символов."
            );
        }

        return result;
    }

    private String validateDescription(String value) {
        String result = value == null ? "" : value.trim();

        if (result.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                    "Описание не должно превышать "
                            + MAX_DESCRIPTION_LENGTH + " символов."
            );
        }

        return result.isEmpty() ? null : result;
    }

    private void saveCategory(
            Category selectedCategory,
            CategoryFormData data
    ) {
        boolean editing = selectedCategory != null;

        setBusy(true);
        statusLabel.setText("Сохранение категории...");

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                Response response;

                if (editing) {
                    UpdateCategoryData request =
                            new UpdateCategoryData(
                                    selectedCategory.getCategoryId(),
                                    data.categoryName(),
                                    data.description(),
                                    data.productType()
                            );

                    response = authService.sendAuthenticatedRequest(
                            RequestType.UPDATE_CATEGORY,
                            request
                    );
                } else {
                    CreateCategoryData request =
                            new CreateCategoryData(
                                    data.categoryName(),
                                    data.description(),
                                    data.productType()
                            );

                    response = authService.sendAuthenticatedRequest(
                            RequestType.CREATE_CATEGORY,
                            request
                    );
                }

                checkSuccess(response);
                return null;
            }
        };

        task.setOnSucceeded(event -> {
            statusLabel.setText(editing
                    ? "Категория обновлена."
                    : "Категория создана.");

            loadCategories();
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText("Ошибка сохранения категории.");

            showError(error == null
                    ? "Не удалось сохранить категорию."
                    : error.getMessage());
        });

        Thread thread = new Thread(
                task,
                "category-save-thread"
        );

        thread.setDaemon(true);
        thread.start();
    }

    private void loadCategories() {
        setBusy(true);
        statusLabel.setText("Загрузка категорий...");

        Task<List<Category>> task = new Task<>() {
            @Override
            protected List<Category> call() throws Exception {
                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_CATEGORIES,
                                null
                        );

                checkSuccess(response);

                return convertCategories(response);
            }
        };

        task.setOnSucceeded(event -> {
            categories.setAll(task.getValue());

            setBusy(false);

            statusLabel.setText(
                    "Загружено категорий: " + categories.size()
            );
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText("Ошибка загрузки категорий.");

            showError(error == null
                    ? "Не удалось загрузить категории."
                    : error.getMessage());
        });

        Thread thread = new Thread(
                task,
                "category-load-thread"
        );

        thread.setDaemon(true);
        thread.start();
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

    private void checkSuccess(Response response) {
        if (response == null) {
            throw new IllegalStateException(
                    "Сервер не вернул ответ."
            );
        }

        if (response.getStatus() != ResponseStatus.SUCCESS) {
            throw new IllegalStateException(
                    response.getMessage() == null
                            ? "Операция не выполнена."
                            : response.getMessage()
            );
        }
    }

    private void updateSelectionActions() {
        editButton.setDisable(
                categoryTable.getSelectionModel().getSelectedItem() == null
        );
    }

    private void setBusy(boolean busy) {
        refreshButton.setDisable(busy);
        createButton.setDisable(busy);
        categoryTable.setDisable(busy);

        if (busy) {
            editButton.setDisable(true);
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

    private record CategoryFormData(
            String categoryName,
            String description,
            ProductType productType
    ) {
    }
}
