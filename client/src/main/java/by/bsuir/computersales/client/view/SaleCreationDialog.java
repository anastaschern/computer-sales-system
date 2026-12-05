
package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class SaleCreationDialog extends Dialog<Long> {

    private static final ButtonType CREATE_BUTTON =
            new ButtonType(
                    "Оформить продажу",
                    ButtonBar.ButtonData.OK_DONE
            );

    private final ClientAuthService authService;

    private final ComboBox<Customer> customerComboBox =
            new ComboBox<>();

    private final ComboBox<Product> productComboBox =
            new ComboBox<>();

    private final ComboBox<PaymentType> paymentTypeComboBox =
            new ComboBox<>();

    private final Spinner<Integer> quantitySpinner =
            new Spinner<>();

    private final ObservableList<CartItem> cartItems =
            FXCollections.observableArrayList();

    private final TableView<CartItem> cartTable =
            new TableView<>();

    private final Label totalLabel =
            new Label("Итого: 0.00 BYN");

    private final Label statusLabel =
            new Label("Загрузка покупателей и товаров...");

    private final Button addButton =
            new Button("Добавить товар");

    private final Button removeButton =
            new Button("Удалить из корзины");

    public SaleCreationDialog(ClientAuthService authService) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не должен быть null."
            );
        }

        this.authService = authService;

        setTitle("Оформление продажи");
        setHeaderText("Выберите покупателя и товары");

        getDialogPane().getButtonTypes().addAll(
                CREATE_BUTTON,
                ButtonType.CANCEL
        );

        getDialogPane().setContent(createContent());

        Button createButton = (Button) getDialogPane()
                .lookupButton(CREATE_BUTTON);

        createButton.setDisable(true);

        createButton.addEventFilter(
                ActionEvent.ACTION,
                event -> {
                    event.consume();
                    submitSale(createButton);
                }
        );

        configureConverters();
        configureTable();
        configureControls();

        loadData(createButton);
    }

    private VBox createContent() {
        GridPane fields = new GridPane();
        fields.setHgap(12);
        fields.setVgap(10);
        fields.setPadding(new Insets(10));

        fields.add(new Label("Покупатель:"), 0, 0);
        fields.add(customerComboBox, 1, 0);

        fields.add(new Label("Тип оплаты:"), 0, 1);
        fields.add(paymentTypeComboBox, 1, 1);

        fields.add(new Label("Товар:"), 0, 2);
        fields.add(productComboBox, 1, 2);

        fields.add(new Label("Количество:"), 0, 3);
        fields.add(quantitySpinner, 1, 3);

        customerComboBox.setPrefWidth(420);
        productComboBox.setPrefWidth(420);

        HBox cartButtons = new HBox(
                10,
                addButton,
                removeButton
        );
        cartButtons.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(
                12,
                fields,
                cartButtons,
                new Label("Корзина продажи:"),
                cartTable,
                totalLabel,
                statusLabel
        );

        content.setPadding(new Insets(8));
        content.setPrefWidth(720);
        content.setPrefHeight(480);

        VBox.setVgrow(cartTable, javafx.scene.layout.Priority.ALWAYS);

        return content;
    }

    private void configureConverters() {
        customerComboBox.setConverter(
                new StringConverter<>() {
                    @Override
                    public String toString(Customer customer) {
                        if (customer == null) {
                            return "";
                        }

                        String phone = customer.getPhone() == null
                                ? ""
                                : " (" + customer.getPhone() + ")";

                        return customer.getFullName() + phone;
                    }

                    @Override
                    public Customer fromString(String value) {
                        return null;
                    }
                }
        );

        productComboBox.setConverter(
                new StringConverter<>() {
                    @Override
                    public String toString(Product product) {
                        if (product == null) {
                            return "";
                        }

                        return product.getProductName()
                                + " — "
                                + product.getPrice().toPlainString()
                                + " BYN; остаток: "
                                + product.getStockQuantity();
                    }

                    @Override
                    public Product fromString(String value) {
                        return null;
                    }
                }
        );

        paymentTypeComboBox.setConverter(
                new StringConverter<>() {
                    @Override
                    public String toString(PaymentType type) {
                        if (type == null) {
                            return "";
                        }

                        return switch (type) {
                            case FULL_PAYMENT -> "Полная оплата";
                            case INSTALLMENT -> "Рассрочка";
                        };
                    }

                    @Override
                    public PaymentType fromString(String value) {
                        return null;
                    }
                }
        );
    }

    private void configureTable() {
        TableColumn<CartItem, String> nameColumn =
                new TableColumn<>("Товар");

        nameColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(
                        cell.getValue().product().getProductName()
                )
        );

        TableColumn<CartItem, String> priceColumn =
                new TableColumn<>("Цена");

        priceColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(
                        cell.getValue().product()
                                .getPrice().toPlainString()
                                + " BYN"
                )
        );

        TableColumn<CartItem, String> quantityColumn =
                new TableColumn<>("Количество");

        quantityColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(
                        String.valueOf(cell.getValue().quantity())
                )
        );

        TableColumn<CartItem, String> sumColumn =
                new TableColumn<>("Сумма");

        sumColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(
                        calculateItemTotal(cell.getValue())
                                .toPlainString() + " BYN"
                )
        );

        cartTable.getColumns().addAll(
                nameColumn,
                priceColumn,
                quantityColumn,
                sumColumn
        );

        cartTable.setItems(cartItems);
        cartTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        cartTable.setPlaceholder(
                new Label("Корзина пока пуста.")
        );
    }

    private void configureControls() {
        paymentTypeComboBox.setItems(
                FXCollections.observableArrayList(
                        PaymentType.FULL_PAYMENT,
                        PaymentType.INSTALLMENT
                )
        );
        paymentTypeComboBox.setValue(PaymentType.FULL_PAYMENT);

        quantitySpinner.setEditable(true);
        quantitySpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        1,
                        1,
                        1
                )
        );

        productComboBox.setOnAction(event -> updateQuantityLimit());

        addButton.setOnAction(event -> addProduct());
        removeButton.setOnAction(event -> removeProduct());

        removeButton.setDisable(true);

        cartTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) ->
                        removeButton.setDisable(newValue == null)
                );
    }

    private void loadData(Button createButton) {
        Task<LoadedData> task = new Task<>() {
            @Override
            protected LoadedData call() throws Exception {
                Response customersResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_CUSTOMERS,
                                null
                        );

                if (customersResponse.getStatus()
                        != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            customersResponse.getMessage()
                    );
                }

                List<Customer> customers =
                        convertCustomers(customersResponse);

                Response productsResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_PRODUCTS,
                                null
                        );

                if (productsResponse.getStatus()
                        != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            productsResponse.getMessage()
                    );
                }

                List<Product> products =
                        convertProducts(productsResponse);

                return new LoadedData(customers, products);
            }
        };

        task.setOnSucceeded(event -> {
            LoadedData data = task.getValue();

            customerComboBox.setItems(
                    FXCollections.observableArrayList(data.customers())
            );

            productComboBox.setItems(
                    FXCollections.observableArrayList(
                            data.products().stream()
                                    .filter(product ->
                                            product.getStockQuantity() > 0)
                                    .toList()
                    )
            );

            if (!data.customers().isEmpty()) {
                customerComboBox.getSelectionModel().selectFirst();
            }

            if (!productComboBox.getItems().isEmpty()) {
                productComboBox.getSelectionModel().selectFirst();
                updateQuantityLimit();
            }

            boolean ready = !data.customers().isEmpty()
                    && !productComboBox.getItems().isEmpty();

            createButton.setDisable(!ready);
            addButton.setDisable(!ready);

            if (!ready) {
                statusLabel.setText(
                        "Нет покупателей или товаров в наличии."
                );
            } else {
                statusLabel.setText(
                        "Данные загружены. Можно оформлять продажу."
                );
            }
        });

        task.setOnFailed(event -> {
            Throwable error = task.getException();

            statusLabel.setText(
                    "Ошибка загрузки: "
                            + (error == null
                            ? "неизвестная ошибка"
                            : error.getMessage())
            );

            showError(
                    "Не удалось загрузить данные",
                    statusLabel.getText()
            );
        });

        Thread thread = new Thread(
                task,
                "sale-dialog-data-loader"
        );

        thread.setDaemon(true);
        thread.start();
    }

    private List<Customer> convertCustomers(Response response) {
        if (!(response.getPayload() instanceof List<?> received)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный список покупателей."
            );
        }

        List<Customer> result = new ArrayList<>();

        for (Object item : received) {
            if (!(item instanceof Customer customer)) {
                throw new IllegalStateException(
                        "Получен объект неизвестного типа вместо покупателя."
                );
            }

            result.add(customer);
        }

        return result;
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

    private void updateQuantityLimit() {
        Product product = productComboBox.getValue();

        if (product == null) {
            return;
        }

        int maxQuantity = Math.max(1, product.getStockQuantity());

        quantitySpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        1,
                        maxQuantity,
                        1
                )
        );
    }

    private void addProduct() {
        Product product = productComboBox.getValue();

        if (product == null) {
            showError("Не выбран товар", "Выберите товар из списка.");
            return;
        }

        int quantity = quantitySpinner.getValue();

        CartItem existingItem = cartItems.stream()
                .filter(item -> item.product().getProductId()
                        .equals(product.getProductId()))
                .findFirst()
                .orElse(null);

        int newQuantity = quantity;

        if (existingItem != null) {
            newQuantity += existingItem.quantity();
        }

        if (newQuantity > product.getStockQuantity()) {
            showError(
                    "Недостаточно товара",
                    "На складе доступно: "
                            + product.getStockQuantity()
                            + ". В корзине уже учтено: "
                            + (existingItem == null
                            ? 0
                            : existingItem.quantity())
                            + "."
            );
            return;
        }

        if (existingItem == null) {
            cartItems.add(new CartItem(product, quantity));
        } else {
            int index = cartItems.indexOf(existingItem);

            cartItems.set(
                    index,
                    new CartItem(product, newQuantity)
            );
        }

        updateTotal();
        statusLabel.setText("Товар добавлен в корзину.");
    }

    private void removeProduct() {
        CartItem selected =
                cartTable.getSelectionModel().getSelectedItem();

        if (selected == null) {
            return;
        }

        cartItems.remove(selected);
        updateTotal();
    }

    private BigDecimal calculateItemTotal(CartItem item) {
        return item.product().getPrice()
                .multiply(BigDecimal.valueOf(item.quantity()));
    }

    private void updateTotal() {
        BigDecimal total = cartItems.stream()
                .map(this::calculateItemTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        totalLabel.setText(
                "Итого: " + total.toPlainString() + " BYN"
        );
    }

    private void submitSale(Button createButton) {
        Customer customer = customerComboBox.getValue();
        PaymentType paymentType = paymentTypeComboBox.getValue();

        if (customer == null) {
            showError(
                    "Не выбран покупатель",
                    "Выберите покупателя."
            );
            return;
        }

        if (paymentType == null) {
            showError(
                    "Не выбран тип оплаты",
                    "Выберите тип оплаты."
            );
            return;
        }

        if (cartItems.isEmpty()) {
            showError(
                    "Корзина пуста",
                    "Добавьте хотя бы один товар."
            );
            return;
        }

        List<SaleItemData> items = cartItems.stream()
                .map(item -> new SaleItemData(
                        item.product().getProductId(),
                        item.quantity()
                ))
                .toList();

        CreateSaleData saleData = new CreateSaleData(
                customer.getCustomerId(),
                paymentType,
                items
        );

        createButton.setDisable(true);
        addButton.setDisable(true);
        removeButton.setDisable(true);
        statusLabel.setText("Оформление продажи...");

        Task<Long> task = new Task<>() {
            @Override
            protected Long call() throws Exception {
                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.CREATE_SALE,
                                saleData
                        );

                if (response.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            response.getMessage() == null
                                    ? "Сервер не смог оформить продажу."
                                    : response.getMessage()
                    );
                }

                if (!(response.getPayload() instanceof Long saleId)) {
                    throw new IllegalStateException(
                            "Сервер не вернул идентификатор продажи."
                    );
                }

                return saleId;
            }
        };

        task.setOnSucceeded(event -> {
            setResult(task.getValue());
            close();
        });

        task.setOnFailed(event -> {
            Throwable error = task.getException();

            String message = error == null
                    ? "Неизвестная ошибка."
                    : error.getMessage();

            statusLabel.setText("Ошибка оформления продажи: " + message);

            createButton.setDisable(false);
            addButton.setDisable(false);
            removeButton.setDisable(
                    cartTable.getSelectionModel().getSelectedItem() == null
            );

            showError(
                    "Не удалось оформить продажу",
                    message
            );
        });

        Thread thread = new Thread(
                task,
                "sale-creation-worker"
        );

        thread.setDaemon(true);
        thread.start();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private record CartItem(Product product, int quantity) {
    }

    private record LoadedData(
            List<Customer> customers,
            List<Product> products
    ) {
    }
}
