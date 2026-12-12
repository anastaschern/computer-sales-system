package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.model.AuditEvent;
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
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;

import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Окно просмотра журнала аудита.
 */
public class AuditLogDialog extends Dialog<Void> {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ClientAuthService authService;
    private final ObservableList<AuditEvent> events;
    private final TableView<AuditEvent> auditTable;
    private final Button refreshButton;
    private final Label statusLabel;

    public AuditLogDialog(ClientAuthService authService) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не может быть null."
            );
        }

        this.authService = authService;
        events = FXCollections.observableArrayList();

        auditTable = new TableView<>();
        refreshButton = new Button("Обновить");
        statusLabel = new Label("Загрузка журнала аудита...");

        setTitle("Журнал аудита");
        setHeaderText("История действий пользователей");

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(1050, 600);

        createTable();
        createContent();

        refreshButton.setOnAction(event -> loadAuditEvents());

        setOnShown(event -> loadAuditEvents());
    }

    /**
     * Создаёт таблицу событий аудита.
     */
    private void createTable() {
        TableColumn<AuditEvent, String> idColumn =
                new TableColumn<>("ID записи");
        idColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getLogId()));

        TableColumn<AuditEvent, String> timeColumn =
                new TableColumn<>("Дата и время");
        timeColumn.setCellValueFactory(cell -> {
            AuditEvent event = cell.getValue();

            return textValue(event.getEventTime() == null
                    ? null
                    : DATE_FORMAT.format(event.getEventTime()));
        });

        TableColumn<AuditEvent, String> userColumn =
                new TableColumn<>("ID пользователя");
        userColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getUserId()));

        TableColumn<AuditEvent, String> actionColumn =
                new TableColumn<>("Действие");
        actionColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getAction()));

        TableColumn<AuditEvent, String> entityTypeColumn =
                new TableColumn<>("Тип сущности");
        entityTypeColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getEntityType()));

        TableColumn<AuditEvent, String> entityIdColumn =
                new TableColumn<>("ID сущности");
        entityIdColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getEntityId()));

        TableColumn<AuditEvent, String> detailsColumn =
                new TableColumn<>("Подробности");
        detailsColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getDetails()));

        auditTable.getColumns().addAll(
                idColumn,
                timeColumn,
                userColumn,
                actionColumn,
                entityTypeColumn,
                entityIdColumn,
                detailsColumn
        );

        auditTable.setItems(events);
        auditTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        auditTable.setPlaceholder(
                new Label("Записи аудита отсутствуют.")
        );
    }

    /**
     * Создаёт содержимое окна.
     */
    private void createContent() {


        HBox toolbar = new HBox(
                12,
                refreshButton,
                statusLabel
        );

        VBox content = new VBox(
                12,
                toolbar,
                auditTable
        );

        content.setPadding(new Insets(10));
        VBox.setVgrow(auditTable, Priority.ALWAYS);

        getDialogPane().setContent(content);
    }

    /**
     * Загружает события аудита в фоновом потоке.
     */
    private void loadAuditEvents() {
        refreshButton.setDisable(true);
        statusLabel.setText("Загрузка журнала аудита...");

        Task<List<AuditEvent>> task = new Task<>() {
            @Override
            protected List<AuditEvent> call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.GET_AUDIT_LOG,
                        null
                );

                if (response.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(
                            response.getMessage() == null
                                    ? "Не удалось загрузить журнал аудита."
                                    : response.getMessage()
                    );
                }

                Serializable payload = response.getPayload();

                if (!(payload instanceof List<?> receivedEvents)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректный список событий аудита."
                    );
                }

                List<AuditEvent> result = new ArrayList<>();

                for (Object item : receivedEvents) {
                    if (!(item instanceof AuditEvent auditEvent)) {
                        throw new IllegalStateException(
                                "Сервер вернул событие неизвестного типа."
                        );
                    }

                    result.add(auditEvent);
                }

                return result;
            }
        };

        task.setOnSucceeded(event -> {
            events.setAll(task.getValue());

            statusLabel.setText(
                    "Загружено записей: " + events.size()
            );

            refreshButton.setDisable(false);
        });

        task.setOnFailed(event -> {
            Throwable error = task.getException();

            String message = error == null
                    ? "Неизвестная ошибка."
                    : error.getMessage();

            statusLabel.setText(
                    "Ошибка загрузки журнала аудита."
            );

            refreshButton.setDisable(false);

            Alert alert = new Alert(Alert.AlertType.ERROR);

            if (getDialogPane().getScene() != null) {
                alert.initOwner(
                        getDialogPane().getScene().getWindow()
                );
            }

            alert.setTitle("Ошибка загрузки");
            alert.setHeaderText(
                    "Не удалось получить журнал аудита"
            );
            alert.setContentText(message);
            alert.showAndWait();
        });

        Thread thread = new Thread(
                task,
                "audit-log-loader"
        );

        thread.setDaemon(true);
        thread.start();
    }

    private ReadOnlyStringWrapper textValue(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }
}
