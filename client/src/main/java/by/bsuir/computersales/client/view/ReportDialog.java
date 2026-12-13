
package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.ReportRequestData;
import by.bsuir.computersales.common.dto.ReportRow;
import by.bsuir.computersales.common.dto.ReportType;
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
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Окно формирования и просмотра системных отчётов.
 */
public class ReportDialog extends Dialog<Void> {

    private static final ButtonType CLOSE_BUTTON =
            new ButtonType("Закрыть", ButtonBar.ButtonData.CANCEL_CLOSE);

    private final ClientAuthService authService;

    private final ComboBox<ReportType> reportTypeComboBox =
            new ComboBox<>();

    private final DatePicker startDatePicker =
            new DatePicker();

    private final DatePicker endDatePicker =
            new DatePicker();

    private final Button generateButton =
            new Button("Сформировать отчёт");

    private final Label statusLabel =
            new Label("Выберите тип отчёта.");

    private final ObservableList<ReportRow> rows =
            FXCollections.observableArrayList();

    private final TableView<ReportRow> reportTable =
            new TableView<>();

    public ReportDialog(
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

        this.authService = authService;

        setTitle("Системные отчёты");
        setHeaderText("Формирование и просмотр отчётов");

        getDialogPane().getButtonTypes().add(CLOSE_BUTTON);
        getDialogPane().setPrefSize(1000, 620);

        configureReportTypes(roleType);
        configureDatePickers();
        configureTable();
        configureControls();

        getDialogPane().setContent(createContent());
    }

    /**
     * Настраивает список отчётов с учётом роли пользователя.
     */
    private void configureReportTypes(RoleType roleType) {
        List<ReportType> availableTypes = new ArrayList<>();

        switch (roleType) {
            case ADMIN -> {
                availableTypes.add(ReportType.SALES_BY_PERIOD);
                availableTypes.add(ReportType.PRODUCT_STOCK);
                availableTypes.add(
                        ReportType.INSTALLMENT_APPLICATIONS_BY_STATUS
                );
            }
            case SALES_MANAGER -> {
                availableTypes.add(ReportType.SALES_BY_PERIOD);
                availableTypes.add(ReportType.PRODUCT_STOCK);
            }
            case INSTALLMENT_SPECIALIST -> {
                availableTypes.add(ReportType.PRODUCT_STOCK);
                availableTypes.add(
                        ReportType.INSTALLMENT_APPLICATIONS_BY_STATUS
                );
            }
        }

        reportTypeComboBox.setItems(
                FXCollections.observableArrayList(availableTypes)
        );

        reportTypeComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(ReportType type) {
                return getReportTypeName(type);
            }

            @Override
            public ReportType fromString(String value) {
                return null;
            }
        });

        if (!availableTypes.isEmpty()) {
            reportTypeComboBox.getSelectionModel().selectFirst();
        }
    }

    /**
     * Настраивает поля выбора периода.
     */
    private void configureDatePickers() {
        LocalDate today = LocalDate.now();

        startDatePicker.setValue(today.withDayOfMonth(1));
        endDatePicker.setValue(today);

        startDatePicker.setEditable(false);
        endDatePicker.setEditable(false);
    }

    /**
     * Создаёт столбцы таблицы отчёта.
     */
    private void configureTable() {
        TableColumn<ReportRow, String> nameColumn =
                new TableColumn<>("Наименование");

        nameColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getName()));

        TableColumn<ReportRow, String> detailsColumn =
                new TableColumn<>("Подробности");

        detailsColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getDetails()));

        TableColumn<ReportRow, String> quantityColumn =
                new TableColumn<>("Количество");

        quantityColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getQuantity()));

        TableColumn<ReportRow, String> amountColumn =
                new TableColumn<>("Сумма");

        amountColumn.setCellValueFactory(cell -> {
            ReportRow row = cell.getValue();

            return textValue(row.getAmount() == null
                    ? ""
                    : row.getAmount().toPlainString() + " BYN");
        });

        reportTable.getColumns().addAll(
                nameColumn,
                detailsColumn,
                quantityColumn,
                amountColumn
        );

        reportTable.setItems(rows);
        reportTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        reportTable.setPlaceholder(
                new Label("Данные отчёта отсутствуют.")
        );
    }

    /**
     * Настраивает обработчики элементов управления.
     */
    private void configureControls() {
        reportTypeComboBox.setPrefWidth(300);

        reportTypeComboBox.setOnAction(event -> updateDateControls());

        generateButton.setOnAction(event -> generateReport());

        updateDateControls();
    }

    /**
     * Создаёт содержимое окна.
     */
    private VBox createContent() {
        GridPane filters = new GridPane();
        filters.setHgap(12);
        filters.setVgap(10);
        filters.setPadding(new Insets(10));

        filters.add(new Label("Тип отчёта:"), 0, 0);
        filters.add(reportTypeComboBox, 1, 0);

        filters.add(new Label("Начальная дата:"), 0, 1);
        filters.add(startDatePicker, 1, 1);

        filters.add(new Label("Конечная дата:"), 2, 1);
        filters.add(endDatePicker, 3, 1);

        HBox toolbar = new HBox(
                12,
                generateButton,
                statusLabel
        );

        VBox content = new VBox(
                12,
                filters,
                toolbar,
                reportTable
        );

        content.setPadding(new Insets(10));
        VBox.setVgrow(reportTable, Priority.ALWAYS);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);

        return content;
    }

    /**
     * Включает выбор дат только для отчёта по продажам.
     */
    private void updateDateControls() {
        boolean periodRequired =
                reportTypeComboBox.getValue()
                        == ReportType.SALES_BY_PERIOD;

        startDatePicker.setDisable(!periodRequired);
        endDatePicker.setDisable(!periodRequired);
    }

    /**
     * Формирует отчёт на сервере в фоновом потоке.
     */
    private void generateReport() {
        ReportType reportType = reportTypeComboBox.getValue();

        if (reportType == null) {
            showError(
                    "Не выбран отчёт",
                    "Выберите тип отчёта."
            );
            return;
        }

        LocalDate startDate = null;
        LocalDate endDate = null;

        if (reportType == ReportType.SALES_BY_PERIOD) {
            startDate = startDatePicker.getValue();
            endDate = endDatePicker.getValue();

            if (startDate == null || endDate == null) {
                showError(
                        "Не указан период",
                        "Укажите начальную и конечную даты."
                );
                return;
            }

            if (endDate.isBefore(startDate)) {
                showError(
                        "Некорректный период",
                        "Конечная дата не может быть раньше начальной."
                );
                return;
            }
        }

        ReportRequestData requestData = new ReportRequestData(
                reportType,
                startDate,
                endDate
        );

        generateButton.setDisable(true);
        reportTypeComboBox.setDisable(true);
        statusLabel.setText("Формирование отчёта...");

        Task<List<ReportRow>> task = new Task<>() {
            @Override
            protected List<ReportRow> call() throws Exception {
                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.GENERATE_REPORT,
                                requestData
                        );

                if (response.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            response.getMessage() == null
                                    ? "Сервер не смог сформировать отчёт."
                                    : response.getMessage()
                    );
                }

                Serializable payload = response.getPayload();

                if (!(payload instanceof List<?> receivedRows)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный результат отчёта."
                    );
                }

                List<ReportRow> result = new ArrayList<>();

                for (Object item : receivedRows) {
                    if (!(item instanceof ReportRow reportRow)) {
                        throw new IllegalStateException(
                                "Сервер вернул строку неизвестного типа."
                        );
                    }

                    result.add(reportRow);
                }

                return result;
            }
        };

        task.setOnSucceeded(event -> {
            rows.setAll(task.getValue());

            statusLabel.setText(
                    "Отчёт сформирован. Строк: " + rows.size()
            );

            generateButton.setDisable(false);
            reportTypeComboBox.setDisable(false);
        });

        task.setOnFailed(event -> {
            Throwable error = task.getException();

            String message = error == null
                    ? "Неизвестная ошибка."
                    : error.getMessage();

            statusLabel.setText("Ошибка формирования отчёта.");

            generateButton.setDisable(false);
            reportTypeComboBox.setDisable(false);

            showError(
                    "Не удалось сформировать отчёт",
                    message
            );
        });

        Thread thread = new Thread(
                task,
                "report-generator"
        );

        thread.setDaemon(true);
        thread.start();
    }

    private String getReportTypeName(ReportType type) {
        if (type == null) {
            return "";
        }

        return switch (type) {
            case SALES_BY_PERIOD -> "Продажи за период";
            case PRODUCT_STOCK -> "Остатки товаров";
            case INSTALLMENT_APPLICATIONS_BY_STATUS ->
                    "Заявки на рассрочку по статусам";
        };
    }

    private ReadOnlyStringWrapper textValue(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);

        if (getDialogPane().getScene() != null) {
            alert.initOwner(
                    getDialogPane().getScene().getWindow()
            );
        }

        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
