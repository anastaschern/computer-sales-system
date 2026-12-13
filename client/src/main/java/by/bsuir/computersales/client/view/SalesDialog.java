
package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.model.Sale;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;

import javafx.beans.property.ReadOnlyStringWrapper;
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
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class SalesDialog extends Dialog<Void> {

    private final ClientAuthService authService;
    private final TableView<Sale> salesTable;
    private final Label statusLabel;
    private final Button refreshButton;

    public SalesDialog(ClientAuthService authService) {
        this.authService = authService;

        setTitle("Продажи");
        setHeaderText("Список доступных продаж");

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        salesTable = new TableView<>();
        statusLabel = new Label("Загрузка продаж...");
        refreshButton = new Button("Обновить");

        createTableColumns();

        salesTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
        salesTable.setPlaceholder(
                new Label("Продажи не найдены.")
        );

        refreshButton.setOnAction(event -> loadSales());

        HBox toolbar = new HBox(10, refreshButton, statusLabel);
        VBox content = new VBox(12, toolbar, salesTable);
        content.setPadding(new Insets(12));

        getDialogPane().setContent(content);
        getDialogPane().setPrefSize(850, 500);

        loadSales();
    }

    private void createTableColumns() {
        TableColumn<Sale, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                text(cell.getValue().getSaleId())
        );

        TableColumn<Sale, String> customerColumn =
                new TableColumn<>("Покупатель");

        customerColumn.setCellValueFactory(cell -> {
            Sale sale = cell.getValue();

            return text(
                    sale.getCustomer() == null
                            ? "—"
                            : sale.getCustomer().getFullName()
            );
        });

        TableColumn<Sale, String> dateColumn =
                new TableColumn<>("Дата");

        dateColumn.setCellValueFactory(cell ->
                text(cell.getValue().getSaleDate())
        );

        TableColumn<Sale, String> paymentTypeColumn =
                new TableColumn<>("Тип оплаты");

        paymentTypeColumn.setCellValueFactory(cell ->
                text(cell.getValue().getPaymentType())
        );

        TableColumn<Sale, String> amountColumn =
                new TableColumn<>("Сумма");

        amountColumn.setCellValueFactory(cell ->
                text(formatMoney(cell.getValue().getTotalAmount()))
        );

        TableColumn<Sale, String> statusColumn =
                new TableColumn<>("Статус");

        statusColumn.setCellValueFactory(cell ->
                text(cell.getValue().getStatus())
        );

        salesTable.getColumns().addAll(
                idColumn,
                customerColumn,
                dateColumn,
                paymentTypeColumn,
                amountColumn,
                statusColumn
        );
    }

    private void loadSales() {
        refreshButton.setDisable(true);
        statusLabel.setText("Загрузка продаж...");

        Task<List<Sale>> task = new Task<>() {
            @Override
            protected List<Sale> call() throws Exception {
                Response response = authService.sendAuthenticatedRequest(
                        RequestType.GET_SALES,
                        null
                );

                return readList(
                        response,
                        Sale.class,
                        "Не удалось получить список продаж."
                );
            }
        };

        task.setOnSucceeded(event -> {
            salesTable.getItems().setAll(task.getValue());
            statusLabel.setText(
                    "Количество продаж: " + task.getValue().size()
            );
            refreshButton.setDisable(false);
        });

        task.setOnFailed(event -> {
            statusLabel.setText("Не удалось загрузить продажи.");
            refreshButton.setDisable(false);

            showError(
                    "Ошибка загрузки продаж",
                    getErrorMessage(task.getException())
            );
        });

        Thread thread = new Thread(task, "sales-loader");
        thread.setDaemon(true);
        thread.start();
    }

    private <T> List<T> readList(
            Response response,
            Class<T> itemType,
            String errorMessage
    ) {
        if (response == null
                || response.getStatus() != ResponseStatus.SUCCESS) {
            throw new IllegalStateException(
                    response == null || response.getMessage() == null
                            ? errorMessage
                            : response.getMessage()
            );
        }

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

    private ReadOnlyStringWrapper text(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }

    private String formatMoney(BigDecimal amount) {
        return amount == null
                ? "—"
                : amount.toPlainString() + " BYN";
    }

    private String getErrorMessage(Throwable error) {
        return error == null || error.getMessage() == null
                ? "Неизвестная ошибка."
                : error.getMessage();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
