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
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Окно просмотра и рассмотрения заявок на рассрочку.
 */
public class ApplicationsDialog extends Dialog<Void> {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ClientAuthService authService;
    private final boolean canReview;

    private final ObservableList<InstallmentApplication> applications =
            FXCollections.observableArrayList();

    private final TableView<InstallmentApplication> applicationTable =
            new TableView<>();

    private final ComboBox<String> statusFilter = new ComboBox<>();

    private final Button refreshButton = new Button("Обновить");
    private final Button reviewButton = new Button("Рассмотреть заявку");

    private final Label statusLabel = new Label("Загрузка заявок...");

    public ApplicationsDialog(
            ClientAuthService authService,
            RoleType roleType
    ) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не может быть null."
            );
        }
        if (roleType == null) {
            throw new IllegalArgumentException(
                    "Роль пользователя не может быть null."
            );
        }
        if (roleType != RoleType.SALES_MANAGER
                && roleType != RoleType.INSTALLMENT_SPECIALIST) {
            throw new IllegalArgumentException(
                    "Просмотр заявок недоступен для этой роли."
            );
        }

        this.authService = authService;
        this.canReview = roleType == RoleType.INSTALLMENT_SPECIALIST;

        setTitle("Заявки на рассрочку");
        setHeaderText(canReview
                ? "Просмотр и рассмотрение заявок на рассрочку"
                : "Заявки на рассрочку, оформленные вами");

        getDialogPane().getButtonTypes().add(
                new ButtonType("Закрыть", ButtonBar.ButtonData.CANCEL_CLOSE)
        );
        getDialogPane().setPrefSize(1050, 620);

        configureFilter();
        configureTable();
        configureActions();
        getDialogPane().setContent(createContent());

        setOnShown(event -> loadApplications());
    }

    private void configureFilter() {
        statusFilter.setItems(FXCollections.observableArrayList(
                "Все статусы",
                "Создана",
                "На рассмотрении",
                "Одобрена",
                "Отклонена",
                "Возвращена",
                "В процессе",
                "Завершена"
        ));
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.setOnAction(event -> applyStatusFilter());
    }

    private void configureTable() {
        TableColumn<InstallmentApplication, String> idColumn =
                new TableColumn<>("№ заявки");
        idColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getApplicationId()));

        TableColumn<InstallmentApplication, String> saleColumn =
                new TableColumn<>("№ продажи");
        saleColumn.setCellValueFactory(cell -> {
            InstallmentApplication application = cell.getValue();
            return textValue(application.getSale() == null
                    ? null : application.getSale().getSaleId());
        });

        TableColumn<InstallmentApplication, String> customerColumn =
                new TableColumn<>("Покупатель");
        customerColumn.setCellValueFactory(cell -> {
            InstallmentApplication application = cell.getValue();
            return textValue(application.getSale() == null
                    || application.getSale().getCustomer() == null
                    ? null : application.getSale().getCustomer().getFullName());
        });

        TableColumn<InstallmentApplication, String> dateColumn =
                new TableColumn<>("Дата заявки");
        dateColumn.setCellValueFactory(cell -> {
            var date = cell.getValue().getApplicationDate();
            return textValue(date == null ? null : DATE_FORMAT.format(date));
        });

        TableColumn<InstallmentApplication, String> termColumn =
                new TableColumn<>("Срок");
        termColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getTermMonths() + " мес."));

        TableColumn<InstallmentApplication, String> downPaymentColumn =
                new TableColumn<>("Первоначальный взнос");
        downPaymentColumn.setCellValueFactory(cell ->
                textValue(formatMoney(cell.getValue().getDownPaymentAmount())));

        TableColumn<InstallmentApplication, String> statusColumn =
                new TableColumn<>("Статус");
        statusColumn.setCellValueFactory(cell ->
                textValue(getStatusName(cell.getValue().getStatus())));

        applicationTable.getColumns().addAll(
                idColumn,
                saleColumn,
                customerColumn,
                dateColumn,
                termColumn,
                downPaymentColumn,
                statusColumn
        );
        applicationTable.setItems(applications);
        applicationTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        applicationTable.setPlaceholder(
                new Label("Заявки не найдены.")
        );
    }

    private HBox createContent() {
        HBox filters = new HBox(
                10,
                new Label("Фильтр по статусу:"),
                statusFilter,
                refreshButton,
                reviewButton
        );

        VBox content = new VBox(
                12,
                filters,
                applicationTable,
                statusLabel
        );
        content.setPadding(new Insets(10));
        VBox.setVgrow(applicationTable, Priority.ALWAYS);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);

        return new HBox(content);
    }

    private void configureActions() {
        refreshButton.setOnAction(event -> loadApplications());
        reviewButton.setDisable(true);
        reviewButton.setVisible(canReview);
        reviewButton.setManaged(canReview);

        applicationTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, selected) -> {
                    reviewButton.setDisable(
                            !canReview || selected == null
                                    || !isReviewable(selected)
                    );
                });

        reviewButton.setOnAction(event -> {
            InstallmentApplication selected =
                    applicationTable.getSelectionModel().getSelectedItem();
            if (selected != null && isReviewable(selected)) {
                reviewApplication(selected);
            }
        });
    }

    private void loadApplications() {
        setBusy(true);
        statusLabel.setText("Загрузка заявок...");

        Task<List<InstallmentApplication>> task = new Task<>() {
            @Override
            protected List<InstallmentApplication> call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.GET_INSTALLMENT_APPLICATIONS,
                        null
                );
                ensureSuccess(response, "Не удалось загрузить заявки.");
                if (!(response.getPayload() instanceof List<?> received)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный список заявок."
                    );
                }

                List<InstallmentApplication> result = new ArrayList<>();
                for (Object item : received) {
                    if (!(item instanceof InstallmentApplication application)) {
                        throw new IllegalStateException(
                                "Получен объект неизвестного типа вместо заявки."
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
            setBusy(false);
            statusLabel.setText("Загружено заявок: " + applications.size());
        });

        task.setOnFailed(event -> {
            setBusy(false);
            Throwable error = task.getException();
            statusLabel.setText("Ошибка загрузки заявок.");
            showError("Не удалось загрузить заявки",
                    error == null ? "Неизвестная ошибка." : error.getMessage());
        });

        startTask(task, "installment-applications-loader");
    }

    private void applyStatusFilter() {
        String selected = statusFilter.getValue();
        InstallmentApplicationStatus wanted = getStatusByName(selected);

        List<InstallmentApplication> filtered = applications.stream()
                .filter(application -> wanted == null
                        || application.getStatus() == wanted)
                .toList();

        applicationTable.setItems(
                FXCollections.observableArrayList(filtered)
        );
        reviewButton.setDisable(
                !canReview
                        || applicationTable.getSelectionModel().getSelectedItem() == null
                        || !isReviewable(applicationTable.getSelectionModel().getSelectedItem())
        );
    }

    private void reviewApplication(InstallmentApplication application) {
        List<DecisionOption> options = List.of(
                new DecisionOption("Одобрить", InstallmentApplicationStatus.APPROVED),
                new DecisionOption("Отклонить", InstallmentApplicationStatus.REJECTED),
                new DecisionOption("Вернуть на уточнение", InstallmentApplicationStatus.RETURNED)
        );

        javafx.scene.control.ChoiceDialog<DecisionOption> decisionDialog =
                new javafx.scene.control.ChoiceDialog<>(options.get(0), options);
        decisionDialog.setTitle("Рассмотрение заявки №"
                + application.getApplicationId());
        decisionDialog.setHeaderText("Выберите решение по заявке");
        decisionDialog.setContentText("Решение:");

        Optional<DecisionOption> decision = decisionDialog.showAndWait();
        if (decision.isEmpty()) {
            return;
        }

        String reason = null;
        InstallmentApplicationStatus decisionStatus =
                decision.get().status();

        if (decisionStatus == InstallmentApplicationStatus.REJECTED
                || decisionStatus == InstallmentApplicationStatus.RETURNED) {
            TextInputDialog reasonDialog = new TextInputDialog();
            reasonDialog.setTitle("Причина решения");
            reasonDialog.setHeaderText("Укажите причину");
            reasonDialog.setContentText("Причина:");
            Optional<String> enteredReason = reasonDialog.showAndWait();

            if (enteredReason.isEmpty()) {
                return;
            }
            reason = enteredReason.get().trim();
            if (reason.isBlank()) {
                showError("Не указана причина",
                        "Для отклонения или возврата заявки необходимо указать причину.");
                return;
            }
        }

        submitReview(application, decisionStatus, reason);
    }

    private void submitReview(
            InstallmentApplication application,
            InstallmentApplicationStatus decisionStatus,
            String reason
    ) {
        setBusy(true);
        statusLabel.setText("Сохранение решения по заявке...");

        ReviewApplicationData data = new ReviewApplicationData(
                application.getApplicationId(),
                decisionStatus,
                reason
        );

        Task<ReviewResult> task = new Task<>() {
            @Override
            protected ReviewResult call() throws Exception {
                Response reviewResponse = authService.sendAuthenticatedRequest(
                        RequestType.REVIEW_APPLICATION,
                        data
                );
                ensureSuccess(reviewResponse, "Не удалось сохранить решение.");

                if (!(reviewResponse.getPayload() instanceof InstallmentApplication updated)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректную заявку после рассмотрения."
                    );
                }

                List<PaymentScheduleItem> schedule = List.of();
                if (decisionStatus == InstallmentApplicationStatus.APPROVED) {
                    Response scheduleResponse = authService.sendAuthenticatedRequest(
                            RequestType.GET_PAYMENT_SCHEDULE,
                            updated.getApplicationId()
                    );
                    ensureSuccess(scheduleResponse,
                            "Заявка одобрена, но не удалось получить график платежей.");
                    schedule = convertSchedule(scheduleResponse.getPayload());
                }

                return new ReviewResult(updated, schedule);
            }
        };

        task.setOnSucceeded(event -> {
            setBusy(false);
            showReviewResult(task.getValue());
            loadApplications();
        });

        task.setOnFailed(event -> {
            setBusy(false);
            Throwable error = task.getException();
            statusLabel.setText("Ошибка рассмотрения заявки.");
            showError("Не удалось рассмотреть заявку",
                    error == null ? "Неизвестная ошибка." : error.getMessage());
        });

        startTask(task, "installment-application-review");
    }

    private List<PaymentScheduleItem> convertSchedule(Serializable payload) {
        if (!(payload instanceof List<?> received)) {
            throw new IllegalStateException(
                    "Сервер вернул некорректный график платежей."
            );
        }

        List<PaymentScheduleItem> result = new ArrayList<>();
        for (Object item : received) {
            if (!(item instanceof PaymentScheduleItem scheduleItem)) {
                throw new IllegalStateException(
                        "В графике обнаружена запись неизвестного типа."
                );
            }
            result.add(scheduleItem);
        }
        return result;
    }

    private void showReviewResult(ReviewResult result) {
        InstallmentApplication application = result.application();
        StringBuilder message = new StringBuilder();

        message.append("Статус заявки: ")
                .append(getStatusName(application.getStatus()));

        if (application.getDecisionReason() != null
                && !application.getDecisionReason().isBlank()) {
            message.append("\nПричина: ")
                    .append(application.getDecisionReason());
        }

        if (!result.schedule().isEmpty()) {
            message.append("\n\nГрафик платежей:");
            for (PaymentScheduleItem item : result.schedule()) {
                message.append("\n№")
                        .append(item.getPaymentNumber())
                        .append(" — ")
                        .append(item.getDueDate())
                        .append(" — ")
                        .append(formatMoney(item.getPlannedAmount()))
                        .append(" BYN");
            }
        }

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Результат рассмотрения");
        alert.setHeaderText("Решение по заявке №"
                + application.getApplicationId() + " сохранено");
        alert.setContentText(message.toString());
        alert.getDialogPane().setMinWidth(480);
        alert.showAndWait();
    }

    private boolean isReviewable(InstallmentApplication application) {
        return application.getStatus() == InstallmentApplicationStatus.CREATED
                || application.getStatus() == InstallmentApplicationStatus.ON_REVIEW;
    }

    private void setBusy(boolean busy) {
        refreshButton.setDisable(busy);
        statusFilter.setDisable(busy);
        applicationTable.setDisable(busy);
        reviewButton.setDisable(busy || !canReview
                || applicationTable.getSelectionModel().getSelectedItem() == null
                || !isReviewable(applicationTable.getSelectionModel().getSelectedItem()));
    }

    private void startTask(Task<?> task, String threadName) {
        Thread thread = new Thread(task, threadName);
        thread.setDaemon(true);
        thread.start();
    }

    private void ensureSuccess(Response response, String fallbackMessage) {
        if (response == null || response.getStatus() != ResponseStatus.SUCCESS) {
            throw new IllegalStateException(
                    response == null || response.getMessage() == null
                            ? fallbackMessage : response.getMessage()
            );
        }
    }

    private String getStatusName(InstallmentApplicationStatus status) {
        if (status == null) {
            return "Неизвестен";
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

    private InstallmentApplicationStatus getStatusByName(String name) {
        if (name == null || name.equals("Все статусы")) {
            return null;
        }
        for (InstallmentApplicationStatus status :
                InstallmentApplicationStatus.values()) {
            if (getStatusName(status).equals(name)) {
                return status;
            }
        }
        return null;
    }

    private String formatMoney(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString();
    }

    private ReadOnlyStringWrapper textValue(Object value) {
        return new ReadOnlyStringWrapper(value == null ? "" : value.toString());
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message == null || message.isBlank()
                ? "Неизвестная ошибка." : message);
        alert.showAndWait();
    }

    private record DecisionOption(
            String title,
            InstallmentApplicationStatus status
    ) {
        @Override
        public String toString() {
            return title;
        }
    }

    private record ReviewResult(
            InstallmentApplication application,
            List<PaymentScheduleItem> schedule
    ) {
    }
}
