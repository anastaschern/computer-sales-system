
package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.CreateInstallmentApplicationData;
import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import javafx.beans.property.ReadOnlyStringWrapper;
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
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public class SaleCreationDialog extends Dialog<Long> {

    private static final ButtonType CREATE_BUTTON =
            new ButtonType(
                    "Оформить продажу",
                    ButtonBar.ButtonData.OK_DONE
            );

    private static final int MIN_INSTALLMENT_TERM = 3;
    private static final int MAX_INSTALLMENT_TERM = 24;

    private static final BigDecimal MIN_DOWN_PAYMENT_PERCENT =
            new BigDecimal("10");

    private static final BigDecimal MAX_FINANCED_AMOUNT =
            new BigDecimal("10000.00");

    private static final int MONEY_SCALE = 2;

    private final ClientAuthService authService;

    private final ComboBox<Customer> customerComboBox =
            new ComboBox<>();

    private final ComboBox<Product> productComboBox =
            new ComboBox<>();

    private final ComboBox<PaymentType> paymentTypeComboBox =
            new ComboBox<>();

    private final Spinner<Integer> quantitySpinner =
            new Spinner<>();

    private final Spinner<Integer> termSpinner =
            new Spinner<>();

    private final TextField downPaymentField =
            new TextField();

    private final Label installmentInfoLabel =
            new Label();

    private final VBox installmentPane =
            new VBox(8);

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

        termSpinner.setEditable(false);
        termSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        MIN_INSTALLMENT_TERM,
                        MAX_INSTALLMENT_TERM,
                        12
                )
        );
        termSpinner.setPrefWidth(120);

        downPaymentField.setPromptText("Например, 1500.00");
        downPaymentField.setPrefWidth(180);

        GridPane installmentFields = new GridPane();
        installmentFields.setHgap(12);
        installmentFields.setVgap(8);

        installmentFields.add(
                new Label("Срок (месяцев):"),
                0,
                0
        );
        installmentFields.add(termSpinner, 1, 0);

        installmentFields.add(
                new Label("Первоначальный взнос (BYN):"),
                0,
                1
        );
        installmentFields.add(downPaymentField, 1, 1);

        installmentPane.getChildren().addAll(
                installmentFields,
                installmentInfoLabel
        );

        installmentPane.setPadding(new Insets(8));
        installmentPane.setStyle(
                "-fx-border-color: #b0b0b0; "
                        + "-fx-border-radius: 4; "
                        + "-fx-background-radius: 4;"
        );

        installmentPane.setVisible(false);
        installmentPane.setManaged(false);

        HBox cartButtons = new HBox(
                10,
                addButton,
                removeButton
        );
        cartButtons.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(
                12,
                fields,
                installmentPane,
                cartButtons,
                new Label("Корзина продажи:"),
                cartTable,
                totalLabel,
                statusLabel
        );

        content.setPadding(new Insets(8));
        content.setPrefWidth(720);
        content.setPrefHeight(540);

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

        paymentTypeComboBox.setOnAction(
                event -> updateInstallmentVisibility()
        );

        downPaymentField.textProperty().addListener(
                (observable, oldValue, newValue) ->
                        updateInstallmentInfo()
        );

        termSpinner.valueProperty().addListener(
                (observable, oldValue, newValue) ->
                        updateInstallmentInfo()
        );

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

    private void updateInstallmentVisibility() {
        boolean installmentSelected =
                paymentTypeComboBox.getValue() == PaymentType.INSTALLMENT;

        installmentPane.setVisible(installmentSelected);
        installmentPane.setManaged(installmentSelected);

        if (installmentSelected) {
            if (downPaymentField.getText().isBlank()) {
                downPaymentField.setText(
                        calculateMinimumDownPayment().toPlainString()
                );
            }

            updateInstallmentInfo();
        }
    }

    private BigDecimal calculateTotal() {
        return cartItems.stream()
                .map(this::calculateItemTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateMinimumDownPayment() {
        BigDecimal total = calculateTotal();

        BigDecimal percentageMinimum = total
                .multiply(MIN_DOWN_PAYMENT_PERCENT)
                .divide(
                        new BigDecimal("100"),
                        MONEY_SCALE,
                        RoundingMode.CEILING
                );

        BigDecimal financingMinimum = total
                .subtract(MAX_FINANCED_AMOUNT)
                .max(BigDecimal.ZERO);

        return percentageMinimum
                .max(financingMinimum)
                .setScale(MONEY_SCALE, RoundingMode.CEILING);
    }

    private void updateInstallmentInfo() {
        BigDecimal total = calculateTotal();

        if (total.signum() <= 0) {
            installmentInfoLabel.setText(
                    "Добавьте товары, чтобы рассчитать условия рассрочки."
            );
            return;
        }

        BigDecimal minimumDownPayment =
                calculateMinimumDownPayment();

        String downPaymentText = downPaymentField.getText();

        if (downPaymentText == null || downPaymentText.isBlank()) {
            installmentInfoLabel.setText(
                    "Минимальный первоначальный взнос: "
                            + minimumDownPayment.toPlainString()
                            + " BYN."
            );
            return;
        }

        try {
            BigDecimal downPayment = parseMoney(downPaymentText);

            BigDecimal financedAmount = total.subtract(downPayment);

            installmentInfoLabel.setText(
                    "Минимальный взнос: "
                            + minimumDownPayment.toPlainString()
                            + " BYN. Финансирование: "
                            + financedAmount.toPlainString()
                            + " BYN."
            );
        } catch (NumberFormatException exception) {
            installmentInfoLabel.setText(
                    "Введите корректную сумму первоначального взноса."
            );
        }
    }

    private BigDecimal parseMoney(String value) {
        return new BigDecimal(
                value.trim().replace(',', '.')
        ).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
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
        BigDecimal total = calculateTotal();

        totalLabel.setText(
                "Итого: " + total.toPlainString() + " BYN"
        );

        updateInstallmentInfo();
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

        int termMonths = termSpinner.getValue();
        BigDecimal downPayment = null;

        if (paymentType == PaymentType.INSTALLMENT) {
            try {
                downPayment = parseMoney(
                        downPaymentField.getText()
                );
            } catch (RuntimeException exception) {
                showError(
                        "Некорректный первоначальный взнос",
                        "Введите сумму числом, например 1500.00."
                );
                return;
            }

            BigDecimal total = calculateTotal();
            BigDecimal minimumDownPayment =
                    calculateMinimumDownPayment();

            if (termMonths < MIN_INSTALLMENT_TERM
                    || termMonths > MAX_INSTALLMENT_TERM) {
                showError(
                        "Некорректный срок",
                        "Срок рассрочки должен составлять от "
                                + MIN_INSTALLMENT_TERM
                                + " до "
                                + MAX_INSTALLMENT_TERM
                                + " месяцев."
                );
                return;
            }

            if (downPayment.compareTo(BigDecimal.ZERO) <= 0
                    || downPayment.compareTo(total) >= 0) {
                showError(
                        "Некорректный первоначальный взнос",
                        "Первоначальный взнос должен быть больше нуля "
                                + "и меньше стоимости продажи."
                );
                return;
            }

            if (downPayment.compareTo(minimumDownPayment) < 0) {
                showError(
                        "Недостаточный первоначальный взнос",
                        "Минимальный первоначальный взнос для этой продажи: "
                                + minimumDownPayment.toPlainString()
                                + " BYN."
                );
                return;
            }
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

        BigDecimal finalDownPayment = downPayment;

        createButton.setDisable(true);
        addButton.setDisable(true);
        removeButton.setDisable(true);
        statusLabel.setText("Оформление продажи...");

        Task<SubmissionResult> task = new Task<>() {
            @Override
            protected SubmissionResult call() throws Exception {
                Response saleResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.CREATE_SALE,
                                saleData
                        );

                if (saleResponse.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            saleResponse.getMessage() == null
                                    ? "Сервер не смог оформить продажу."
                                    : saleResponse.getMessage()
                    );
                }

                if (!(saleResponse.getPayload() instanceof Long saleId)) {
                    throw new IllegalStateException(
                            "Сервер не вернул идентификатор продажи."
                    );
                }

                if (paymentType == PaymentType.FULL_PAYMENT) {
                    return new SubmissionResult(saleId, null);
                }

                CreateInstallmentApplicationData applicationData =
                        new CreateInstallmentApplicationData(
                                saleId,
                                termMonths,
                                finalDownPayment
                        );

                Response applicationResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.CREATE_INSTALLMENT_APPLICATION,
                                applicationData
                        );

                if (applicationResponse.getStatus()
                        != ResponseStatus.SUCCESS) {
                    String message = applicationResponse.getMessage() == null
                            ? "Не удалось создать заявку на рассрочку."
                            : applicationResponse.getMessage();

                    return new SubmissionResult(
                            saleId,
                            message
                    );
                }

                if (!(applicationResponse.getPayload() instanceof Long)) {
                    return new SubmissionResult(
                            saleId,
                            "Продажа создана, но сервер не вернул "
                                    + "идентификатор заявки на рассрочку."
                    );
                }

                return new SubmissionResult(saleId, null);
            }
        };

        task.setOnSucceeded(event -> {
            SubmissionResult result = task.getValue();

            if (result.warning() != null) {
                setResult(result.saleId());
                close();

                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Продажа создана");
                alert.setHeaderText(
                        "Продажа оформлена, но заявка на рассрочку не создана"
                );
                alert.setContentText(
                        result.warning()
                                + "\n\nПродажа №"
                                + result.saleId()
                                + " уже сохранена. "
                                + "Не создавайте её повторно."
                );
                alert.showAndWait();

                return;
            }

            setResult(result.saleId());
            close();
        });

        task.setOnFailed(event -> {
            Throwable error = task.getException();

            String message = error == null
                    ? "Неизвестная ошибка."
                    : error.getMessage();

            statusLabel.setText(
                    "Ошибка оформления продажи: " + message
            );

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

    private record SubmissionResult(
            Long saleId,
            String warning
    ) {
    }
}
