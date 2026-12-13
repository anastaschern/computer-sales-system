package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;

import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.common.model.ProductType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import by.bsuir.computersales.client.view.CustomerDialog;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.Sale;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;
import by.bsuir.computersales.common.model.RoleType;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Главное окно системы.
 *
 * Отображает пользователя и доступный ему каталог товаров.
 */
public class MainView extends BorderPane {

    private final ClientAuthService authService;

    private final TableView<Product> productTable;
    private final ObservableList<Product> products;
    private final FilteredList<Product> filteredProducts;
    private final Button createSaleButton;
    private final Button auditLogButton;
    private final Button customersButton;
    private final Button productManagementButton;
    private final Button applicationsButton;
    private final Button paymentsButton;
    private final Button usersButton;
    private final Button salesButton;
    private final boolean canViewSales;

    private final boolean canManageUsers;
    private final boolean canViewPayments;
    private final boolean canViewApplications;
    private final boolean canManageProducts;
    private final boolean canCreateSales;
    private final boolean canViewAuditLog;
    private final boolean canManageCustomers;
    private final TextField searchField;
    private final Button refreshButton;
    private final Button logoutButton;
    private final Label statusLabel;
    private final Button reportButton;

    public MainView(User user, ClientAuthService authService) {
        if (user == null) {
            throw new IllegalArgumentException(
                    "Пользователь не может быть null."
            );
        }

        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не может быть null."
            );
        }

        this.authService = authService;
        canCreateSales = user.getRole() != null
                && user.getRole().getRoleType() == RoleType.SALES_MANAGER;

        canViewAuditLog = user.getRole() != null
                && user.getRole().getRoleType() == RoleType.ADMIN;

        canManageCustomers = user.getRole() != null
                && (user.getRole().getRoleType() == RoleType.ADMIN
                || user.getRole().getRoleType() == RoleType.SALES_MANAGER);
        canViewApplications = user.getRole() != null
                && (user.getRole().getRoleType() == RoleType.SALES_MANAGER
                || user.getRole().getRoleType() == RoleType.INSTALLMENT_SPECIALIST);
        canManageProducts = user.getRole() != null
                && user.getRole().getRoleType() == RoleType.ADMIN;
        canManageUsers = user.getRole() != null
                && user.getRole().getRoleType() == RoleType.ADMIN;
        canViewPayments = user.getRole() != null
                && (user.getRole().getRoleType() == RoleType.SALES_MANAGER
                || user.getRole().getRoleType() == RoleType.INSTALLMENT_SPECIALIST);
        canViewSales = user.getRole() != null
                && (user.getRole().getRoleType() == RoleType.SALES_MANAGER
                || user.getRole().getRoleType() == RoleType.INSTALLMENT_SPECIALIST);

        createSaleButton = new Button("Оформить продажу");
        auditLogButton = new Button("Журнал аудита");
        customersButton = new Button("Покупатели");
        productManagementButton = new Button("Управление товарами");
        reportButton = new Button("Отчёты");
        products = FXCollections.observableArrayList();
        filteredProducts = new FilteredList<>(products, product -> true);
        applicationsButton = new Button("Заявки на рассрочку");
        paymentsButton = new Button("Платежи");
        productTable = new TableView<>();
        searchField = new TextField();
        refreshButton = new Button("Обновить");
        logoutButton = new Button("Выйти из системы");
        statusLabel = new Label("Загрузка каталога...");
        usersButton = new Button("Пользователи");
        salesButton = new Button("Продажи");
        createHeader(user);
        createCatalog();
        createFooter();

        // Загружаем каталог после создания окна.
        loadProducts();
    }

    /**
     * Создаёт верхнюю область окна.
     */
    private void createHeader(User user) {
        Label titleLabel = new Label(
                "Система учёта продаж компьютерной техники"
        );
        titleLabel.setStyle(
                "-fx-font-size: 22px; -fx-font-weight: bold;"
        );

        String roleDescription = user.getRole() == null
                ? "Не определена"
                : user.getRole().getDescription();

        Label userLabel = new Label(
                "Пользователь: " + user.getLogin()
                        + " | Роль: " + roleDescription
        );

        userLabel.setStyle("-fx-font-size: 13px;");

        VBox header = new VBox(8, titleLabel, userLabel);
        header.setPadding(new Insets(18));
        header.setStyle("-fx-background-color: #f0f3f6;");

        setTop(header);
    }

    /**
     * Создаёт таблицу каталога и строку поиска.
     */
    private void createCatalog() {
        Label catalogTitle = new Label("Каталог товаров");
        catalogTitle.setStyle(
                "-fx-font-size: 18px; -fx-font-weight: bold;"
        );

        searchField.setPromptText(
                "Поиск по названию, производителю или модели..."
        );

        searchField.textProperty().addListener(
                (observable, oldValue, newValue) -> filterProducts(newValue)
        );
        paymentsButton.setOnAction(
                event -> openPaymentsDialog()
        );
        applicationsButton.setOnAction(
                event -> openApplicationsDialog()
        );
        refreshButton.setOnAction(event -> loadProducts());
        createSaleButton.setOnAction(event -> openSaleDialog());
        auditLogButton.setOnAction(event -> openAuditLogDialog());
        customersButton.setOnAction(event -> openCustomerDialog());
        productManagementButton.setOnAction(
                event -> openProductManagementDialog()
        );
        reportButton.setOnAction(event -> openReportDialog());
        usersButton.setOnAction(event -> openUsersDialog());
        salesButton.setOnAction(event -> openSalesDialog());
        if (!canCreateSales) {
            createSaleButton.setVisible(false);
            createSaleButton.setManaged(false);
        }
        if (!canViewApplications) {
            applicationsButton.setVisible(false);
            applicationsButton.setManaged(false);
        }
        if (!canViewAuditLog) {
            auditLogButton.setVisible(false);
            auditLogButton.setManaged(false);
        }
        if (!canViewPayments) {
            paymentsButton.setVisible(false);
            paymentsButton.setManaged(false);
        }
        if (!canViewSales) {
            salesButton.setVisible(false);
            salesButton.setManaged(false);
        }
        if (!canManageCustomers) {
            customersButton.setVisible(false);
            customersButton.setManaged(false);
        }
        if (!canManageProducts) {
            productManagementButton.setVisible(false);
            productManagementButton.setManaged(false);
        }
        if (!canManageUsers) {
            usersButton.setVisible(false);
            usersButton.setManaged(false);
        }

        HBox toolbar = new HBox(
                10,
                searchField,
                refreshButton,
                productManagementButton,
                createSaleButton,
                customersButton,
                applicationsButton,
                salesButton,
                paymentsButton,
                auditLogButton,
                usersButton,
                reportButton
        );

        toolbar.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        createTableColumns();

        productTable.setItems(filteredProducts);
        productTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        productTable.setPlaceholder(
                new Label("Товары не найдены.")
        );

        VBox content = new VBox(
                12,
                catalogTitle,
                toolbar,
                productTable
        );

        content.setPadding(new Insets(18));
        VBox.setVgrow(productTable, Priority.ALWAYS);

        setCenter(content);
    }

    /**
     * Создаёт столбцы таблицы товаров.
     */
    private void createTableColumns() {
        TableColumn<Product, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getProductId())
        );

        TableColumn<Product, String> nameColumn =
                new TableColumn<>("Название");

        nameColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getProductName())
        );

        TableColumn<Product, String> typeColumn =
                new TableColumn<>("Тип");

        typeColumn.setCellValueFactory(cell ->
                textValue(getProductTypeName(
                        cell.getValue().getProductType()
                ))
        );

        TableColumn<Product, String> manufacturerColumn =
                new TableColumn<>("Производитель");

        manufacturerColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getManufacturer())
        );

        TableColumn<Product, String> modelColumn =
                new TableColumn<>("Модель");

        modelColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getModel())
        );

        TableColumn<Product, String> priceColumn =
                new TableColumn<>("Цена");

        priceColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getPrice() == null
                        ? ""
                        : cell.getValue().getPrice().toPlainString() + " BYN")
        );

        TableColumn<Product, String> stockColumn =
                new TableColumn<>("Количество");

        stockColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getStockQuantity())
        );

        TableColumn<Product, String> categoryColumn =
                new TableColumn<>("Категория");

        categoryColumn.setCellValueFactory(cell ->
                textValue(
                        cell.getValue().getCategory() == null
                                ? ""
                                : cell.getValue().getCategory().getCategoryName()
                )
        );

        productTable.getColumns().addAll(
                idColumn,
                nameColumn,
                typeColumn,
                manufacturerColumn,
                modelColumn,
                priceColumn,
                stockColumn,
                categoryColumn
        );
    }

    private ReadOnlyStringWrapper textValue(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }

    /**
     * Возвращает понятное название типа товара.
     */
    private String getProductTypeName(ProductType type) {
        if (type == null) {
            return "Не указан";
        }

        return switch (type) {
            case LAPTOP -> "Ноутбук";
            case DESKTOP_COMPUTER -> "Настольный компьютер";
            case MONITOR -> "Монитор";
            case PERIPHERAL_DEVICE -> "Периферийное устройство";
        };
    }

    /**
     * Фильтрует товары по строке поиска.
     */
    private void filterProducts(String searchText) {
        if (searchText == null || searchText.isBlank()) {
            filteredProducts.setPredicate(product -> true);
            return;
        }

        String query = searchText
                .trim()
                .toLowerCase(Locale.ROOT);

        filteredProducts.setPredicate(product ->
                contains(product.getProductName(), query)
                        || contains(product.getManufacturer(), query)
                        || contains(product.getModel(), query)
                        || contains(
                        product.getCategory() == null
                                ? null
                                : product.getCategory().getCategoryName(),
                        query
                )
        );
    }

    private boolean contains(String value, String query) {
        return value != null
                && value.toLowerCase(Locale.ROOT).contains(query);
    }
    /**
     * Открывает окно управления товарами.
     */
    private void openProductManagementDialog() {
        if (!canManageProducts) {
            return;
        }

        ProductEditDialog dialog = new ProductEditDialog(authService);

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();

        // Обновляем каталог после возможного изменения товаров.
        loadProducts();
    }

    /**
     * Открывает окно управления покупателями.
     */
    private void openCustomerDialog() {
        if (!canManageCustomers) {
            return;
        }

        CustomerDialog dialog = new CustomerDialog(authService);

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }

    /**
     * Открывает окно просмотра журнала аудита.
     */
    private void openAuditLogDialog() {
        AuditLogDialog dialog = new AuditLogDialog(authService);

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }

    /**
     * Открывает окно просмотра заявок на рассрочку.
     */
    private void openApplicationsDialog() {
        if (!canViewApplications) {
            return;
        }

        User currentUser = authService.getCurrentUser();

        if (currentUser == null
                || currentUser.getRole() == null
                || currentUser.getRole().getRoleType() == null) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка доступа");
            alert.setHeaderText("Не удалось определить роль пользователя");
            alert.setContentText("Повторно войдите в систему.");
            alert.showAndWait();
            return;
        }

        ApplicationsDialog dialog = new ApplicationsDialog(
                authService,
                currentUser.getRole().getRoleType()
        );

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }
    /**
     * Открывает окно управления пользователями.
     */
    private void openUsersDialog() {
        if (!canManageUsers) {
            return;
        }

        User currentUser = authService.getCurrentUser();

        if (currentUser == null
                || currentUser.getRole() == null
                || currentUser.getRole().getRoleType() != RoleType.ADMIN) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка доступа");
            alert.setHeaderText("Управление пользователями недоступно");
            alert.setContentText("Повторно войдите в систему.");
            alert.showAndWait();
            return;
        }

        UsersDialog dialog = new UsersDialog(authService);

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }
    private void openSalesDialog() {
        if (!canViewSales) {
            return;
        }

        SalesDialog dialog = new SalesDialog(authService);

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }
    /**
     * Открывает окно просмотра и регистрации платежей.
     */
    private void openPaymentsDialog() {
        if (!canViewPayments) {
            return;
        }

        User currentUser = authService.getCurrentUser();

        if (currentUser == null
                || currentUser.getRole() == null
                || currentUser.getRole().getRoleType() == null) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка доступа");
            alert.setHeaderText("Не удалось определить роль пользователя");
            alert.setContentText("Повторно войдите в систему.");
            alert.showAndWait();
            return;
        }

        PaymentsDialog dialog = new PaymentsDialog(
                authService,
                currentUser.getRole().getRoleType()
        );

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }
    /**
     * Открывает окно формирования системных отчётов.
     */
    private void openReportDialog() {
        User currentUser = authService.getCurrentUser();

        if (currentUser == null
                || currentUser.getRole() == null
                || currentUser.getRole().getRoleType() == null) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка доступа");
            alert.setHeaderText("Не удалось определить роль пользователя");
            alert.setContentText(
                    "Повторно войдите в систему."
            );
            alert.showAndWait();
            return;
        }

        ReportDialog dialog = new ReportDialog(
                authService,
                currentUser.getRole().getRoleType()
        );

        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }

        dialog.showAndWait();
    }
    /**
     * Открывает окно оформления продажи.
     */
    private void openSaleDialog() {
        SaleCreationDialog dialog =
                new SaleCreationDialog(authService);

        dialog.showAndWait().ifPresent(saleId -> {
            statusLabel.setText(
                    "Продажа №" + saleId + " успешно оформлена."
            );

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Продажа оформлена");
            alert.setHeaderText("Продажа успешно создана");
            alert.setContentText(
                    "Номер продажи: " + saleId
                            + "\nОстатки товаров обновлены."
            );
            alert.showAndWait();

            // Обновляем каталог после изменения складских остатков.
            loadProducts();
        });
    }
    /**
     * Загружает каталог с сервера в фоновом потоке.
     */
    private void loadProducts() {
        refreshButton.setDisable(true);
        statusLabel.setText("Загрузка каталога...");

        Task<List<Product>> task = new Task<>() {
            @Override
            protected List<Product> call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.GET_PRODUCTS,
                        null
                );

                if (response.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            response.getMessage() == null
                                    ? "Не удалось загрузить каталог."
                                    : response.getMessage()
                    );
                }

                Serializable payload = response.getPayload();

                if (!(payload instanceof List<?> receivedProducts)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный список товаров."
                    );
                }

                List<Product> result = new ArrayList<>();

                for (Object item : receivedProducts) {
                    if (!(item instanceof Product product)) {
                        throw new IllegalStateException(
                                "Сервер вернул товар неизвестного типа."
                        );
                    }

                    result.add(product);
                }

                return result;
            }
        };

        task.setOnSucceeded(event -> {
            products.setAll(task.getValue());
            filterProducts(searchField.getText());

            statusLabel.setText(
                    "Загружено товаров: " + products.size()
            );

            refreshButton.setDisable(false);
        });

        task.setOnFailed(event -> {
            Throwable error = task.getException();

            String errorMessage = error == null
                    ? "Неизвестная ошибка"
                    : error.getMessage();

            statusLabel.setText(
                    "Ошибка загрузки каталога: " + errorMessage
            );

            // Показываем всплывающее окно с ошибкой.
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка загрузки каталога");
            alert.setHeaderText("Не удалось загрузить каталог товаров");
            alert.setContentText(errorMessage);
            alert.showAndWait();

            refreshButton.setDisable(false);
        });

        Thread thread = new Thread(
                task,
                "product-catalog-loader"
        );

        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Создаёт нижнюю область окна.
     */
    private void createFooter() {
        statusLabel.setWrapText(true);

        logoutButton.setOnAction(event -> {
            // Обработчик выхода назначается в AppLauncher.
        });

        HBox footer = new HBox(
                15,
                statusLabel,
                logoutButton
        );

        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(12, 18, 12, 18));

        HBox.setHgrow(statusLabel, Priority.ALWAYS);

        setBottom(footer);
    }

    public Button getLogoutButton() {
        return logoutButton;
    }
}
