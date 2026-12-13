package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.ReviewApplicationData;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Диалог просмотра и рассмотрения заявок на рассрочку.
 */
public class ApplicationsDialog extends Dialog<Void> {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ClientAuthService authService;
    private final RoleType currentRole;
    private final boolean canReviewApplications;

    private final ObservableList<InstallmentApplication> applications =
            FXCollections.observableArrayList();

    private final TableView<InstallmentApplication> applicationTable =
            new TableView<>();

    private final ComboBox<InstallmentApplicationStatus> statusFilter =
            new ComboBox<>();

    private final Button refreshButton = new Button("Обновить");
    private final Button reviewButton = new Button("Рассмотреть");
    private final Button scheduleButton = new Button("График платежей");

    private final Label statusLabel = new Label("Загрузка заявок...");

    public ApplicationsDialog(
            ClientAuthService authService,
            RoleType currentRole
    ) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не должен быть null."
            );
        }

        if (currentRole == null) {
            throw new IllegalArgumentException(
                    "Роль пользователя не должна быть null."
            );
        }

        this.authService = authService;
        this.currentRole = currentRole;

        this.canReviewApplications =
                currentRole == RoleType.INSTALLMENT_SPECIALIST;

        setTitle("Заявки на рассрочку");
        setHeaderText("Просмотр и рассмотрение заявок");
        setResizable(true);

        createFilter();
        createTable();
        createButtons();
        createLayout();

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(1050, 620);

        setOnShown(event -> loadApplications());
    }

    private void createFilter() {
        statusFilter.setPromptText("Фильтр по статусу");
        statusFilter.setPrefWidth(230);

        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(
                InstallmentApplicationStatus.values()
        );

        statusFilter.setConverter(
                new StringConverter<>() {
                    @Override
                    public String toString(
                            InstallmentApplicationStatus status
                    ) {
                        return status == null
                                ? "Все статусы"
                                : getStatusLabel(status);
                    }

                    @Override
                    public InstallmentApplicationStatus fromString(
                            String value
                    ) {
                        return null;
                    }
                }
        );

        statusFilter.getSelectionModel().selectFirst();

        statusFilter.valueProperty().addListener(
                (observable, oldValue, newValue) ->
                        applyStatusFilter()
        );
    }

    private void createTable() {
        applicationTable.setItems(applications);
        applicationTable.setPlaceholder(
                new Label("Заявки не найдены.")
        );
        applicationTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        TableColumn<InstallmentApplication, String> idColumn =
                createColumn(
                        "№ заявки",
                        application -> valueOf(
                                application.getApplicationId()
                        )
                );

        TableColumn<InstallmentApplication, String> saleColumn =
                createColumn(
                        "№ продажи",
                        application -> application.getSale() == null
                                ? ""
                                : valueOf(
                                application.getSale().getSaleId()
                        )
                );

        TableColumn<InstallmentApplication, String> managerColumn =
                createColumn(
                        "Сотрудник",
                        application -> {
                            if (application.getSale() == null
                                    || application.getSale().getUser() == null) {
                                return "";
                            }

                            return valueOf(
                                    application.getSale()
                                            .getUser()
                                            .getLogin()
                            );
                        }
                );

        TableColumn<InstallmentApplication, String> dateColumn =
                createColumn(
                        "Дата подачи",
                        application -> formatDate(
                                application.getApplicationDate()
                        )
                );

        TableColumn<InstallmentApplication, String> termColumn =
                createColumn(
                        "Срок, мес.",
                        application -> valueOf(
                                application.getTermMonths()
                        )
                );

        TableColumn<InstallmentApplication, String> downPaymentColumn =
                createColumn(
                        "Первоначальный взнос",
                        application -> formatMoney(
                                application.getDownPaymentAmount()
                        )
                );

        TableColumn<InstallmentApplication, String> statusColumn =
                createColumn(
                        "Статус",
                        application -> getStatusLabel(
                                application.getStatus()
                        )
                );

        applicationTable.getColumns().setAll(
                idColumn,
                saleColumn,
                managerColumn,
                dateColumn,
                termColumn,
                downPaymentColumn,
                statusColumn
        );

        applicationTable.getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (observable, oldValue, newValue) ->
                                updateActionButtons()
                );
    }

    private TableColumn<InstallmentApplication, String> createColumn(
            String title,
            java.util.function.Function<
                    InstallmentApplication,
                    String
                    > valueProvider
    ) {
        TableColumn<InstallmentApplication, String> column =
                new TableColumn<>(title);

        column.setCellValueFactory(
                cellData -> new javafx.beans.property.SimpleStringProperty(
                        valueProvider.apply(cellData.getValue())
                )
        );

        return column;
    }

    private void createButtons() {
        refreshButton.setOnAction(event -> loadApplications());
        reviewButton.setOnAction(event -> reviewSelectedApplication());
        scheduleButton.setOnAction(event -> showSelectedSchedule());

        updateActionButtons();
    }

    private void createLayout() {
        HBox filterBox = new HBox(
                10,
                new Label("Статус:"),
                statusFilter,
                refreshButton
        );

        HBox actionBox = new HBox(
                10,
                reviewButton,
                scheduleButton
        );

        VBox content = new VBox(
                12,
                filterBox,
                applicationTable,
                actionBox,
                statusLabel
        );

        content.setPadding(new Insets(10));

        VBox.setVgrow(applicationTable, javafx.scene.layout.Priority.ALWAYS);

        getDialogPane().setContent(content);
    }

    /**
     * Загружает заявки с сервера.
     */
    private void loadApplications() {
        statusLabel.setText("Загрузка заявок...");
        setControlsDisabled(true);

        Task<List<InstallmentApplication>> task = new Task<>() {
            @Override
            protected List<InstallmentApplication> call()
                    throws Exception {

                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_INSTALLMENT_APPLICATIONS,
                                null
                        );

                checkResponse(
                        response,
                        "Не удалось загрузить список заявок."
                );

                Serializable payload = response.getPayload();

                if (!(payload instanceof List<?> received)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный список заявок."
                    );
                }

                List<InstallmentApplication> result =
                        new ArrayList<>();

                for (Object item : received) {
                    if (!(item instanceof InstallmentApplication application)) {
                        throw new IllegalStateException(
                                "Сервер вернул некорректную запись заявки."
                        );
                    }

                    result.add(application);
                }

                return result;
            }
        };

        task.setOnSucceeded(event -> {
            applications.setAll(task.getValue());
            applyStatusFilter();

            statusLabel.setText(
                    "Загружено заявок: " + applications.size()
            );

            setControlsDisabled(false);
            updateActionButtons();
        });

        task.setOnFailed(event -> {
            setControlsDisabled(false);
            statusLabel.setText("Ошибка загрузки заявок.");

            showError(
                    "Ошибка загрузки",
                    getErrorMessage(task.getException())
            );

            updateActionButtons();
        });

        startTask(task);
    }

    private void applyStatusFilter() {
        InstallmentApplicationStatus selectedStatus =
                statusFilter.getValue();

        if (selectedStatus == null) {
            applicationTable.setItems(applications);
            return;
        }

        ObservableList<InstallmentApplication> filtered =
                FXCollections.observableArrayList();

        for (InstallmentApplication application : applications) {
            if (application.getStatus() == selectedStatus) {
                filtered.add(application);
            }
        }

        applicationTable.setItems(filtered);
    }

    private void updateActionButtons() {
        InstallmentApplication selected =
                applicationTable.getSelectionModel()
                        .getSelectedItem();

        boolean reviewAllowed =
                canReviewApplications
                        && selected != null
                        && (selected.getStatus()
                        == InstallmentApplicationStatus.CREATED
                        || selected.getStatus()
                        == InstallmentApplicationStatus.ON_REVIEW);

        reviewButton.setDisable(!reviewAllowed);

        boolean scheduleAllowed =
                selected != null
                        && (selected.getStatus()
                        == InstallmentApplicationStatus.APPROVED
                        || selected.getStatus()
                        == InstallmentApplicationStatus.IN_PROGRESS
                        || selected.getStatus()
                        == InstallmentApplicationStatus.COMPLETED);

        scheduleButton.setDisable(!scheduleAllowed);
    }

    /**
     * Открывает форму рассмотрения выбранной заявки.
     */
    private void reviewSelectedApplication() {
        InstallmentApplication selected =
                applicationTable.getSelectionModel()
                        .getSelectedItem();

        if (selected == null || !canReviewApplications) {
            return;
        }

        ReviewApplicationData reviewData =
                showReviewDialog(selected);

        if (reviewData == null) {
            return;
        }

        statusLabel.setText("Отправка решения...");
        setControlsDisabled(true);

        Task<ReviewResult> task = new Task<>() {
            @Override
            protected ReviewResult call() throws Exception {
                Response reviewResponse =
                        authService.sendAuthenticatedRequest(
                                RequestType.REVIEW_APPLICATION,
                                reviewData
                        );

                checkResponse(
                        reviewResponse,
                        "Не удалось рассмотреть заявку."
                );

                Serializable payload = reviewResponse.getPayload();

                if (!(payload instanceof InstallmentApplication reviewed)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный результат рассмотрения."
                    );
                }

                List<PaymentScheduleItem> schedule = List.of();

                if (reviewData.decisionStatus()
                        == InstallmentApplicationStatus.APPROVED) {

                    Response scheduleResponse =
                            authService.sendAuthenticatedRequest(
                                    RequestType.GET_PAYMENT_SCHEDULE,
                                    reviewed.getApplicationId()
                            );

                    checkResponse(
                            scheduleResponse,
                            "Заявка одобрена, но не удалось получить график."
                    );

                    schedule = parseSchedule(
                            scheduleResponse.getPayload()
                    );
                }

                return new ReviewResult(reviewed, schedule);
            }
        };

        task.setOnSucceeded(event -> {
            ReviewResult result = task.getValue();

            loadApplications();

            showReviewResult(
                    result.application(),
                    result.schedule()
            );
        });

        task.setOnFailed(event -> {
            setControlsDisabled(false);
            statusLabel.setText("Не удалось рассмотреть заявку.");

            showError(
                    "Ошибка рассмотрения",
                    getErrorMessage(task.getException())
            );

            updateActionButtons();
        });

        startTask(task);
    }

    private ReviewApplicationData showReviewDialog(
            InstallmentApplication application
    ) {
        Dialog<ReviewApplicationData> dialog = new Dialog<>();

        dialog.setTitle("Рассмотрение заявки");
        dialog.setHeaderText(
                "Заявка №" + application.getApplicationId()
        );

        ButtonType applyButton =
                new ButtonType("Применить решение",
                        javafx.scene.control.ButtonBar.ButtonData.OK_DONE);

        dialog.getDialogPane().getButtonTypes().addAll(
                applyButton,
                ButtonType.CANCEL
        );

        ComboBox<InstallmentApplicationStatus> decisionCombo =
                new ComboBox<>();

        decisionCombo.getItems().setAll(
                InstallmentApplicationStatus.APPROVED,
                InstallmentApplicationStatus.REJECTED,
                InstallmentApplicationStatus.RETURNED
        );

        decisionCombo.setConverter(
                new StringConverter<>() {
                    @Override
                    public String toString(
                            InstallmentApplicationStatus status
                    ) {
                        return getStatusLabel(status);
                    }

                    @Override
                    public InstallmentApplicationStatus fromString(
                            String value
                    ) {
                        return null;
                    }
                }
        );

        decisionCombo.getSelectionModel().selectFirst();

        TextArea reasonArea = new TextArea();
        reasonArea.setPromptText(
                "Укажите основание отказа или возврата..."
        );
        reasonArea.setWrapText(true);
        reasonArea.setPrefRowCount(4);

        Label reasonLabel = new Label("Основание решения:");

        Runnable updateReasonState = () -> {
            InstallmentApplicationStatus decision =
                    decisionCombo.getValue();

            boolean reasonRequired =
                    decision == InstallmentApplicationStatus.REJECTED
                            || decision == InstallmentApplicationStatus.RETURNED;

            reasonArea.setDisable(!reasonRequired);

            if (!reasonRequired) {
                reasonArea.clear();
            }

            dialog.getDialogPane()
                    .lookupButton(applyButton)
                    .setDisable(
                            reasonRequired && reasonArea.getText().isBlank()
                    );
        };

        decisionCombo.valueProperty().addListener(
                (observable, oldValue, newValue) ->
                        updateReasonState.run()
        );

        reasonArea.textProperty().addListener(
                (observable, oldValue, newValue) ->
                        updateReasonState.run()
        );

        VBox content = new VBox(
                10,
                new Label("Решение:"),
                decisionCombo,
                reasonLabel,
                reasonArea
        );

        content.setPadding(new Insets(10));
        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(button -> {
            if (button != applyButton) {
                return null;
            }

            return new ReviewApplicationData(
                    application.getApplicationId(),
                    decisionCombo.getValue(),
                    reasonArea.getText().trim()
            );
        });

        updateReasonState.run();

        return dialog.showAndWait().orElse(null);
    }

    /**
     * Показывает результат рассмотрения заявки.
     */
    private void showReviewResult(
            InstallmentApplication application,
            List<PaymentScheduleItem> schedule
    ) {
        StringBuilder message = new StringBuilder();

        message.append("Заявка №")
                .append(application.getApplicationId())
                .append("\nРешение: ")
                .append(getStatusLabel(application.getStatus()));

        if (application.getDecisionReason() != null
                && !application.getDecisionReason().isBlank()) {
            message.append("\nОснование: ")
                    .append(application.getDecisionReason());
        }

        if (!schedule.isEmpty()) {
            message.append("\n\nГрафик платежей:\n");

            for (PaymentScheduleItem item : schedule) {
                message.append("Платёж №")
                        .append(item.getPaymentNumber())
                        .append(" — ")
                        .append(item.getDueDate())
                        .append(" — ")
                        .append(formatMoney(item.getPlannedAmount()))
                        .append('\n');
            }
        }

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Результат рассмотрения");
        alert.setHeaderText("Решение сохранено");
        alert.setContentText(message.toString());
        alert.showAndWait();
    }

    /**
     * Загружает график платежей выбранной заявки.
     */
    private void showSelectedSchedule() {
        InstallmentApplication selected =
                applicationTable.getSelectionModel()
                        .getSelectedItem();

        if (selected == null) {
            return;
        }

        statusLabel.setText("Загрузка графика платежей...");
        setControlsDisabled(true);

        Task<List<PaymentScheduleItem>> task = new Task<>() {
            @Override
            protected List<PaymentScheduleItem> call()
                    throws Exception {

                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_PAYMENT_SCHEDULE,
                                selected.getApplicationId()
                        );

                checkResponse(
                        response,
                        "Не удалось загрузить график платежей."
                );

                return parseSchedule(response.getPayload());
            }
        };

        task.setOnSucceeded(event -> {
            setControlsDisabled(false);
            statusLabel.setText("График платежей загружен.");

            showSchedule(task.getValue());
            updateActionButtons();
        });

        task.setOnFailed(event -> {
            setControlsDisabled(false);
            statusLabel.setText("Ошибка загрузки графика.");

            showError(
                    "Ошибка загрузки графика",
                    getErrorMessage(task.getException())
            );

            updateActionButtons();
        });

        startTask(task);
    }

    private List<PaymentScheduleItem> parseSchedule(
            Serializable payload
    ) {
        if (!(payload instanceof List<?> received)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный график платежей."
            );
        }

        List<PaymentScheduleItem> result = new ArrayList<>();

        for (Object item : received) {
            if (!(item instanceof PaymentScheduleItem scheduleItem)) {
                throw new IllegalStateException(
                        "Сервер вернул некорректную запись графика."
                );
            }

            result.add(scheduleItem);
        }

        return result;
    }

    private void showSchedule(List<PaymentScheduleItem> schedule) {
        StringBuilder message = new StringBuilder();

        if (schedule.isEmpty()) {
            message.append("График платежей пуст.");
        } else {
            for (PaymentScheduleItem item : schedule) {
                message.append("Платёж №")
                        .append(item.getPaymentNumber())
                        .append("\nДата: ")
                        .append(item.getDueDate())
                        .append("\nСумма: ")
                        .append(formatMoney(item.getPlannedAmount()))
                        .append("\n\n");
            }
        }

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("График платежей");
        alert.setHeaderText("График погашения рассрочки");
        alert.setContentText(message.toString());
        alert.getDialogPane().setPrefWidth(450);
        alert.showAndWait();
    }

    private void checkResponse(
            Response response,
            String defaultMessage
    ) {
        if (response == null
                || response.getStatus() != ResponseStatus.SUCCESS) {

            String message = response == null
                    || response.getMessage() == null
                    ? defaultMessage
                    : response.getMessage();

            throw new IllegalStateException(message);
        }
    }

    private void setControlsDisabled(boolean disabled) {
        refreshButton.setDisable(disabled);
        statusFilter.setDisable(disabled);
        applicationTable.setDisable(disabled);

        if (disabled) {
            reviewButton.setDisable(true);
            scheduleButton.setDisable(true);
        }
    }

    private void startTask(Task<?> task) {
        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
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

    private String formatDate(LocalDateTime date) {
        return date == null ? "" : DATE_FORMAT.format(date);
    }

    private String formatMoney(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString();
    }

    private String valueOf(Object value) {
        return value == null ? "" : value.toString();
    }

    private String getStatusLabel(
            InstallmentApplicationStatus status
    ) {
        if (status == null) {
            return "";
        }

        return switch (status) {
            case CREATED -> "Создана";
            case ON_REVIEW -> "На рассмотрении";
            case APPROVED -> "Одобрена";
            case REJECTED -> "Отклонена";
            case RETURNED -> "Возвращена на уточнение";
            case IN_PROGRESS -> "Выполняется";
            case COMPLETED -> "Завершена";
        };
    }

    private record ReviewResult(
            InstallmentApplication application,
            List<PaymentScheduleItem> schedule
    ) {
    }
}
