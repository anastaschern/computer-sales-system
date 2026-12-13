package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.GetPaymentsData;
import by.bsuir.computersales.common.dto.RegisterPaymentData;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.Payment;
import by.bsuir.computersales.common.model.PaymentMethod;
import by.bsuir.computersales.common.model.PaymentPurpose;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.Sale;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Окно просмотра и регистрации платежей.
 */
public class PaymentsDialog extends Stage {

    private final ClientAuthService authService;
    private final RoleType role;
    private final boolean canRegisterPayments;

    private final ObservableList<Sale> sales =
            FXCollections.observableArrayList();

    private final ObservableList<Payment> payments =
            FXCollections.observableArrayList();

    private final ObservableList<InstallmentApplication> applications =
            FXCollections.observableArrayList();

    private final ObservableList<PaymentScheduleItem> schedule =
            FXCollections.observableArrayList();

    private final TableView<Sale> salesTable = new TableView<>();
    private final TableView<Payment> paymentsTable = new TableView<>();
    private final TableView<PaymentScheduleItem> scheduleTable =
            new TableView<>();

    private final ComboBox<InstallmentApplication> applicationCombo =
            new ComboBox<>();

    private final Button refreshButton = new Button("Обновить");
    private final Button registerButton = new Button("Зарегистрировать платёж");

    private final Label statusLabel = new Label("Загрузка данных...");

    public PaymentsDialog(
            ClientAuthService authService,
            RoleType role
    ) {
        if (authService == null || role == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации и роль обязательны."
            );
        }

        this.authService = authService;
        this.role = role;
        this.canRegisterPayments = role == RoleType.SALES_MANAGER;


        setTitle("Учёт платежей");
        initModality(Modality.APPLICATION_MODAL);
        setMinWidth(1050);
        setMinHeight(700);

        createInterface();
        loadInitialData();
    }

    private void createInterface() {
        Label title = new Label("Платежи и графики рассрочки");
        title.setStyle(
                "-fx-font-size: 20px; -fx-font-weight: bold;"
        );

        Label salesTitle = new Label("Доступные продажи");
        salesTitle.setStyle("-fx-font-weight: bold;");

        Label paymentsTitle = new Label("Зарегистрированные платежи");
        paymentsTitle.setStyle("-fx-font-weight: bold;");

        Label scheduleTitle = new Label("График рассрочки");
        scheduleTitle.setStyle("-fx-font-weight: bold;");

        createSalesColumns();
        createPaymentsColumns();
        createScheduleColumns();

        salesTable.setItems(sales);
        paymentsTable.setItems(payments);
        scheduleTable.setItems(schedule);

        salesTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        paymentsTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        scheduleTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        salesTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
                    if (newValue != null) {
                        loadSaleDetails(newValue);
                    }
                });

        applicationCombo.setPromptText("Выберите заявку");
        applicationCombo.setMaxWidth(Double.MAX_VALUE);
        applicationCombo.setConverter(
                new StringConverter<>() {
                    @Override
                    public String toString(InstallmentApplication application) {
                        if (application == null) {
                            return "";
                        }

                        return "Заявка №"
                                + application.getApplicationId()
                                + " — "
                                + getStatusName(application.getStatus());
                    }

                    @Override
                    public InstallmentApplication fromString(String value) {
                        return null;
                    }
                }
        );

        applicationCombo.setOnAction(event -> {
            InstallmentApplication application =
                    applicationCombo.getValue();

            if (application != null) {
                loadSchedule(application);
            } else {
                schedule.clear();
            }
        });

        refreshButton.setOnAction(event -> loadInitialData());

        registerButton.setDisable(!canRegisterPayments);
        registerButton.setOnAction(event -> openRegistrationDialog());

        HBox buttons = new HBox(
                10,
                refreshButton,
                registerButton
        );

        VBox content = new VBox(
                10,
                title,
                salesTitle,
                salesTable,
                new HBox(
                        10,
                        new Label("Заявка:"),
                        applicationCombo
                ),
                scheduleTitle,
                scheduleTable,
                paymentsTitle,
                paymentsTable,
                buttons,
                statusLabel
        );

        content.setPadding(new Insets(15));
        VBox.setVgrow(salesTable, Priority.ALWAYS);
        VBox.setVgrow(scheduleTable, Priority.ALWAYS);
        VBox.setVgrow(paymentsTable, Priority.ALWAYS);

        setScene(new Scene(content, 1150, 780));
    }

    private void createSalesColumns() {
        TableColumn<Sale, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                text(cell.getValue().getSaleId()));

        TableColumn<Sale, String> customerColumn =
                new TableColumn<>("Покупатель");

        customerColumn.setCellValueFactory(cell ->
                text(cell.getValue().getCustomer() == null
                        ? ""
                        : cell.getValue().getCustomer().getFullName()));

        TableColumn<Sale, String> dateColumn =
                new TableColumn<>("Дата");

        dateColumn.setCellValueFactory(cell ->
                text(cell.getValue().getSaleDate()));

        TableColumn<Sale, String> typeColumn =
                new TableColumn<>("Тип оплаты");

        typeColumn.setCellValueFactory(cell ->
                text(getPaymentTypeName(
                        cell.getValue().getPaymentType()
                )));

        TableColumn<Sale, String> amountColumn =
                new TableColumn<>("Сумма");

        amountColumn.setCellValueFactory(cell ->
                text(formatMoney(cell.getValue().getTotalAmount())));

        TableColumn<Sale, String> statusColumn =
                new TableColumn<>("Статус");

        statusColumn.setCellValueFactory(cell ->
                text(cell.getValue().getStatus()));

        salesTable.getColumns().addAll(
                idColumn,
                customerColumn,
                dateColumn,
                typeColumn,
                amountColumn,
                statusColumn
        );
    }

    private void createPaymentsColumns() {
        TableColumn<Payment, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                text(cell.getValue().getPaymentId()));

        TableColumn<Payment, String> dateColumn =
                new TableColumn<>("Дата");

        dateColumn.setCellValueFactory(cell ->
                text(cell.getValue().getPaymentDate()));

        TableColumn<Payment, String> purposeColumn =
                new TableColumn<>("Назначение");

        purposeColumn.setCellValueFactory(cell ->
                text(getPurposeName(
                        cell.getValue().getPaymentPurpose()
                )));

        TableColumn<Payment, String> numberColumn =
                new TableColumn<>("№ платежа");

        numberColumn.setCellValueFactory(cell ->
                text(cell.getValue().getPaymentNumber()));

        TableColumn<Payment, String> amountColumn =
                new TableColumn<>("Сумма");

        amountColumn.setCellValueFactory(cell ->
                text(formatMoney(cell.getValue().getAmount())));

        TableColumn<Payment, String> methodColumn =
                new TableColumn<>("Способ");

        methodColumn.setCellValueFactory(cell ->
                text(getMethodName(
                        cell.getValue().getPaymentMethod()
                )));

        TableColumn<Payment, String> referenceColumn =
                new TableColumn<>("Номер операции");

        referenceColumn.setCellValueFactory(cell ->
                text(cell.getValue().getReferenceNumber()));

        paymentsTable.getColumns().addAll(
                idColumn,
                dateColumn,
                purposeColumn,
                numberColumn,
                amountColumn,
                methodColumn,
                referenceColumn
        );
    }

    private void createScheduleColumns() {
        TableColumn<PaymentScheduleItem, String> numberColumn =
                new TableColumn<>("№");

        numberColumn.setCellValueFactory(cell ->
                text(cell.getValue().getPaymentNumber()));

        TableColumn<PaymentScheduleItem, String> dateColumn =
                new TableColumn<>("Срок оплаты");

        dateColumn.setCellValueFactory(cell ->
                text(cell.getValue().getDueDate()));

        TableColumn<PaymentScheduleItem, String> amountColumn =
                new TableColumn<>("Плановая сумма");

        amountColumn.setCellValueFactory(cell ->
                text(formatMoney(
                        cell.getValue().getPlannedAmount()
                )));

        TableColumn<PaymentScheduleItem, String> paidColumn =
                new TableColumn<>("Оплачено");

        paidColumn.setCellValueFactory(cell ->
                text(formatMoney(getPaidAmount(cell.getValue()))));

        TableColumn<PaymentScheduleItem, String> statusColumn =
                new TableColumn<>("Состояние");

        statusColumn.setCellValueFactory(cell ->
                text(getScheduleStatus(cell.getValue())));

        scheduleTable.getColumns().addAll(
                numberColumn,
                dateColumn,
                amountColumn,
                paidColumn,
                statusColumn
        );
    }

    private void loadInitialData() {
        refreshButton.setDisable(true);
        registerButton.setDisable(true);
        statusLabel.setText("Загрузка продаж и заявок...");

        Task<InitialData> task = new Task<>() {
            @Override
            protected InitialData call() throws Exception {
                Response salesResponse = authService.sendAuthenticatedRequest(
                        RequestType.GET_SALES,
                        null
                );

                List<Sale> receivedSales = readList(
                        salesResponse,
                        Sale.class,
                        "Не удалось получить продажи."
                );

                Response applicationsResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_INSTALLMENT_APPLICATIONS,
                                null
                        );

                List<InstallmentApplication> receivedApplications =
                        readList(
                                applicationsResponse,
                                InstallmentApplication.class,
                                "Не удалось получить заявки."
                        );

                return new InitialData(
                        receivedSales,
                        receivedApplications
                );
            }
        };

        task.setOnSucceeded(event -> {
            InitialData data = task.getValue();

            sales.setAll(data.sales());
            applications.setAll(data.applications());

            payments.clear();
            schedule.clear();
            applicationCombo.getItems().clear();

            refreshButton.setDisable(false);
            registerButton.setDisable(!canRegisterPayments);

            statusLabel.setText(
                    "Продаж: " + sales.size()
                            + ". Заявок: " + applications.size()
            );

            if (!sales.isEmpty()) {
                salesTable.getSelectionModel().selectFirst();
            }
        });

        task.setOnFailed(event -> {

            showError(
                    "Ошибка загрузки",
                    getErrorMessage(task.getException())
            );

            refreshButton.setDisable(false);
            registerButton.setDisable(!canRegisterPayments);
            statusLabel.setText("Не удалось загрузить данные.");
        });

        startTask(task, "payments-initial-loader");
    }

    private void loadSaleDetails(Sale sale) {
        payments.clear();
        schedule.clear();

        List<InstallmentApplication> saleApplications =
                applications.stream()
                        .filter(application ->
                                application.getSale() != null
                                        && Objects.equals(
                                        application.getSale().getSaleId(),
                                        sale.getSaleId()
                                ))
                        .toList();

        applicationCombo.setItems(
                FXCollections.observableArrayList(saleApplications)
        );

        if (!saleApplications.isEmpty()) {
            applicationCombo.getSelectionModel().selectFirst();
        } else {
            applicationCombo.getSelectionModel().clearSelection();
        }

        statusLabel.setText(
                "Загрузка платежей продажи №" + sale.getSaleId() + "..."
        );

        Task<List<Payment>> task = new Task<>() {
            @Override
            protected List<Payment> call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.GET_PAYMENTS,
                        new GetPaymentsData(sale.getSaleId(), null)
                );

                return readList(
                        response,
                        Payment.class,
                        "Не удалось получить платежи."
                );
            }
        };

        task.setOnSucceeded(event -> {
            payments.setAll(task.getValue());

            statusLabel.setText(
                    "Продажа №" + sale.getSaleId()
                            + ". Платежей: " + payments.size()
            );

            scheduleTable.refresh();
        });

        task.setOnFailed(event ->
                showError(
                        "Ошибка загрузки платежей",
                        getErrorMessage(task.getException())
                )
        );

        startTask(task, "payments-sale-loader");
    }

    private void loadSchedule(InstallmentApplication application) {
        schedule.clear();

        statusLabel.setText(
                "Загрузка графика заявки №"
                        + application.getApplicationId() + "..."
        );

        Task<List<PaymentScheduleItem>> task = new Task<>() {
            @Override
            protected List<PaymentScheduleItem> call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.GET_PAYMENT_SCHEDULE,
                        application.getApplicationId()
                );

                return readList(
                        response,
                        PaymentScheduleItem.class,
                        "Не удалось получить график платежей."
                );
            }
        };

        task.setOnSucceeded(event -> {
            schedule.setAll(task.getValue());
            scheduleTable.refresh();

            statusLabel.setText(
                    "График заявки №"
                            + application.getApplicationId()
                            + ". Платежей: " + schedule.size()
            );
        });

        task.setOnFailed(event ->
                showError(
                        "Ошибка загрузки графика",
                        getErrorMessage(task.getException())
                )
        );

        startTask(task, "payments-schedule-loader");
    }

    private void openRegistrationDialog() {
        if (!canRegisterPayments) {
            showError(
                    "Недостаточно прав",
                    "Регистрировать платежи может только менеджер по продажам."
            );
            return;
        }

        Sale sale = salesTable.getSelectionModel().getSelectedItem();

        if (sale == null) {
            showError("Продажа не выбрана", "Сначала выбери продажу.");
            return;
        }

        PaymentPurpose purpose;

        if (sale.getPaymentType() == PaymentType.FULL_PAYMENT) {
            purpose = PaymentPurpose.FULL_PAYMENT;
        } else {
            purpose = chooseInstallmentPurpose();

            if (purpose == null) {
                return;
            }
        }

        InstallmentApplication application = null;
        Integer paymentNumber = null;

        if (purpose != PaymentPurpose.FULL_PAYMENT) {
            application = applicationCombo.getValue();

            if (application == null) {
                showError(
                        "Заявка не выбрана",
                        "Для регистрации платежа выбери заявку."
                );
                return;
            }

            if (purpose == PaymentPurpose.DOWN_PAYMENT
                    && application.getStatus()
                    != InstallmentApplicationStatus.APPROVED) {
                showError(
                        "Невозможно внести взнос",
                        "Первоначальный взнос можно вносить только "
                                + "по одобренной заявке."
                );
                return;
            }

            if (purpose == PaymentPurpose.INSTALLMENT_PAYMENT) {
                PaymentScheduleItem selected =
                        scheduleTable.getSelectionModel().getSelectedItem();

                if (selected == null) {
                    showError(
                            "Платёж не выбран",
                            "Выбери строку графика, по которой нужно внести платёж."
                    );
                    return;
                }

                if (!Objects.equals(
                        selected.getApplication().getApplicationId(),
                        application.getApplicationId()
                )) {
                    showError(
                            "Неверная заявка",
                            "Выбранный платёж относится к другой заявке."
                    );
                    return;
                }

                paymentNumber = selected.getPaymentNumber();

                if (getPaidAmount(selected).compareTo(
                        selected.getPlannedAmount()
                ) >= 0) {
                    showError(
                            "Платёж уже погашен",
                            "По выбранной строке графика задолженности нет."
                    );
                    return;
                }
            }
        }

        Dialog<RegisterPaymentData> dialog =
                createRegistrationForm(sale, purpose, application, paymentNumber);

        Optional<RegisterPaymentData> result = dialog.showAndWait();

        result.ifPresent(this::registerPayment);
    }

    private PaymentPurpose chooseInstallmentPurpose() {
        Dialog<PaymentPurpose> dialog = new Dialog<>();
        dialog.setTitle("Назначение платежа");
        dialog.setHeaderText("Выбери назначение платежа");

        ButtonType downPaymentButton =
                new ButtonType("Первоначальный взнос");

        ButtonType installmentButton =
                new ButtonType("Платёж по графику");

        dialog.getDialogPane().getButtonTypes().addAll(
                downPaymentButton,
                installmentButton,
                ButtonType.CANCEL
        );

        dialog.setResultConverter(button -> {
            if (button == downPaymentButton) {
                return PaymentPurpose.DOWN_PAYMENT;
            }

            if (button == installmentButton) {
                return PaymentPurpose.INSTALLMENT_PAYMENT;
            }

            return null;
        });

        return dialog.showAndWait().orElse(null);
    }

    private Dialog<RegisterPaymentData> createRegistrationForm(
            Sale sale,
            PaymentPurpose purpose,
            InstallmentApplication application,
            Integer paymentNumber
    ) {
        Dialog<RegisterPaymentData> dialog = new Dialog<>();

        dialog.setTitle("Регистрация платежа");
        dialog.setHeaderText(
                "Продажа №" + sale.getSaleId()
                        + " — " + getPurposeName(purpose)
        );

        ButtonType registerType = new ButtonType(
                "Зарегистрировать",
                javafx.scene.control.ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
                registerType,
                ButtonType.CANCEL
        );

        TextField amountField = new TextField();
        amountField.setPromptText("Например, 250.00");

        ComboBox<PaymentMethod> methodCombo =
                new ComboBox<>(
                        FXCollections.observableArrayList(
                                PaymentMethod.values()
                        )
                );

        methodCombo.getSelectionModel().selectFirst();

        DatePicker datePicker = new DatePicker(LocalDate.now());

        TextField referenceField = new TextField();
        referenceField.setPromptText("Необязательно");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(12);
        grid.setPadding(new Insets(15));

        grid.add(new Label("Сумма:"), 0, 0);
        grid.add(amountField, 1, 0);

        grid.add(new Label("Способ оплаты:"), 0, 1);
        grid.add(methodCombo, 1, 1);

        grid.add(new Label("Дата оплаты:"), 0, 2);
        grid.add(datePicker, 1, 2);

        grid.add(new Label("Номер операции:"), 0, 3);
        grid.add(referenceField, 1, 3);

        if (application != null) {
            grid.add(new Label("Заявка:"), 0, 4);
            grid.add(
                    new Label(
                            "№" + application.getApplicationId()
                    ),
                    1,
                    4
            );
        }

        if (paymentNumber != null) {
            grid.add(new Label("Номер платежа:"), 0, 5);
            grid.add(new Label(paymentNumber.toString()), 1, 5);
        }

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(button -> {
            if (button != registerType) {
                return null;
            }

            try {
                BigDecimal amount = new BigDecimal(
                        amountField.getText().trim().replace(',', '.')
                );

                if (datePicker.getValue() == null) {
                    throw new IllegalArgumentException(
                            "Укажи дату платежа."
                    );
                }

                LocalDateTime paymentDate =
                        datePicker.getValue().atStartOfDay();

                return new RegisterPaymentData(
                        sale.getSaleId(),
                        application == null
                                ? null
                                : application.getApplicationId(),
                        paymentNumber,
                        paymentDate,
                        amount,
                        methodCombo.getValue(),
                        purpose,
                        referenceField.getText()
                );

            } catch (NumberFormatException exception) {
                showError(
                        "Некорректная сумма",
                        "Введи сумму в числовом формате, например 250.00."
                );
                return null;

            } catch (IllegalArgumentException exception) {
                showError(
                        "Некорректные данные",
                        exception.getMessage()
                );
                return null;
            }
        });

        return dialog;
    }

    private void registerPayment(RegisterPaymentData data) {
        registerButton.setDisable(true);
        statusLabel.setText("Регистрация платежа...");

        Task<Payment> task = new Task<>() {
            @Override
            protected Payment call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.REGISTER_PAYMENT,
                        data
                );

                checkSuccess(response, "Не удалось зарегистрировать платёж.");

                if (!(response.getPayload() instanceof Payment payment)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный результат регистрации."
                    );
                }

                return payment;
            }
        };

        task.setOnSucceeded(event -> {
            Payment payment = task.getValue();

            statusLabel.setText(
                    "Платёж №" + payment.getPaymentId()
                            + " успешно зарегистрирован."
            );

            registerButton.setDisable(!canRegisterPayments);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Платёж зарегистрирован");
            alert.setHeaderText("Операция выполнена успешно");
            alert.setContentText(
                    "Номер платежа: " + payment.getPaymentId()
                            + "\nСумма: " + formatMoney(payment.getAmount())
            );
            alert.showAndWait();

            Sale selectedSale =
                    salesTable.getSelectionModel().getSelectedItem();

            if (selectedSale != null) {
                loadSaleDetails(selectedSale);
            }

            InstallmentApplication selectedApplication =
                    applicationCombo.getValue();

            if (selectedApplication != null) {
                loadSchedule(selectedApplication);
            }
        });

        task.setOnFailed(event -> {
            registerButton.setDisable(!canRegisterPayments);

            showError(
                    "Ошибка регистрации платежа",
                    getErrorMessage(task.getException())
            );

            statusLabel.setText("Не удалось зарегистрировать платёж.");
        });

        startTask(task, "payment-registration");
    }

    private BigDecimal getPaidAmount(PaymentScheduleItem item) {
        if (item == null || item.getApplication() == null) {
            return BigDecimal.ZERO;
        }

        Long applicationId =
                item.getApplication().getApplicationId();

        return payments.stream()
                .filter(payment ->
                        payment.getPaymentPurpose()
                                == PaymentPurpose.INSTALLMENT_PAYMENT
                                && payment.getApplication() != null
                                && Objects.equals(
                                payment.getApplication().getApplicationId(),
                                applicationId
                        )
                                && Objects.equals(
                                payment.getPaymentNumber(),
                                item.getPaymentNumber()
                        ))
                .map(Payment::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String getScheduleStatus(PaymentScheduleItem item) {
        BigDecimal paid = getPaidAmount(item);

        if (paid.compareTo(item.getPlannedAmount()) >= 0) {
            return "Оплачен";
        }

        if (paid.signum() > 0) {
            return "Частично оплачен";
        }

        if (item.getDueDate().isBefore(LocalDate.now())) {
            return "Просрочен";
        }

        return "Ожидает оплаты";
    }

    private String getPaymentTypeName(PaymentType type) {
        if (type == null) {
            return "Не указан";
        }

        return switch (type) {
            case FULL_PAYMENT -> "Полная оплата";
            case INSTALLMENT -> "Рассрочка";
        };
    }

    private String getPurposeName(PaymentPurpose purpose) {
        if (purpose == null) {
            return "Не указано";
        }

        return switch (purpose) {
            case FULL_PAYMENT -> "Полная оплата";
            case DOWN_PAYMENT -> "Первоначальный взнос";
            case INSTALLMENT_PAYMENT -> "Платёж по графику";
        };
    }

    private String getMethodName(PaymentMethod method) {
        if (method == null) {
            return "Не указан";
        }

        return switch (method) {
            case CASH -> "Наличные";
            case CARD -> "Банковская карта";
            case TRANSFER -> "Банковский перевод";
        };
    }

    private String getStatusName(InstallmentApplicationStatus status) {
        if (status == null) {
            return "Не указан";
        }

        return switch (status) {
            case CREATED -> "Создана";
            case ON_REVIEW -> "На рассмотрении";
            case APPROVED -> "Одобрена";
            case REJECTED -> "Отклонена";
            case RETURNED -> "Возвращена";
            case IN_PROGRESS -> "В процессе";
            case COMPLETED -> "Завершена";
        };
    }

    private String formatMoney(BigDecimal amount) {
        return amount == null
                ? "—"
                : amount.toPlainString() + " BYN";
    }

    private ReadOnlyStringWrapper text(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }

    private <T> List<T> readList(
            Response response,
            Class<T> itemType,
            String errorMessage
    ) {
        checkSuccess(response, errorMessage);

        Object payload = response.getPayload();

        if (!(payload instanceof List<?> received)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный список."
            );
        }

        List<T> result = new ArrayList<>();

        for (Object item : received) {
            if (!itemType.isInstance(item)) {
                throw new IllegalStateException(
                        "Сервер вернул объект неожиданного типа."
                );
            }

            result.add(itemType.cast(item));
        }

        return result;
    }

    private void checkSuccess(Response response, String errorMessage) {
        if (response == null
                || response.getStatus() != ResponseStatus.SUCCESS) {
            throw new IllegalStateException(
                    response == null || response.getMessage() == null
                            ? errorMessage
                            : response.getMessage()
            );
        }
    }

    private String getErrorMessage(Throwable error) {
        if (error == null || error.getMessage() == null) {
            return "Неизвестная ошибка.";
        }

        return error.getMessage();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void startTask(Task<?> task, String threadName) {
        Thread thread = new Thread(task, threadName);
        thread.setDaemon(true);
        thread.start();
    }

    private record InitialData(
            List<Sale> sales,
            List<InstallmentApplication> applications
    ) {
    }
}
