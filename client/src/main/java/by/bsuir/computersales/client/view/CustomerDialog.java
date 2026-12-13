
package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.CreateCustomerData;
import by.bsuir.computersales.common.dto.UpdateCustomerData;
import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Окно просмотра и управления покупателями.
 */
public class CustomerDialog extends Dialog<Void> {

    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_PHONE_LENGTH = 30;
    private static final int MAX_EMAIL_LENGTH = 100;
    private static final int MAX_DOCUMENT_LENGTH = 255;

    private final ClientAuthService authService;

    private final ObservableList<Customer> customers =
            FXCollections.observableArrayList();

    private final FilteredList<Customer> filteredCustomers =
            new FilteredList<>(customers);

    private final TableView<Customer> customerTable =
            new TableView<>();

    private final TextField searchField = new TextField();

    private final Button refreshButton = new Button("Обновить");
    private final Button createButton = new Button("Добавить покупателя");
    private final Button editButton = new Button("Изменить");

    private final Label statusLabel = new Label("Загрузка покупателей...");

    public CustomerDialog(ClientAuthService authService) {
        if (authService == null) {
            throw new IllegalArgumentException(
                    "Сервис авторизации не может быть null."
            );
        }

        this.authService = authService;

        setTitle("Покупатели");
        setHeaderText("Управление сведениями о покупателях");

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(1000, 600);

        createTable();
        createContent();
        configureActions();

        setOnShown(event -> loadCustomers());
    }

    private void createTable() {
        TableColumn<Customer, String> idColumn =
                new TableColumn<>("ID");

        idColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getCustomerId()));

        TableColumn<Customer, String> nameColumn =
                new TableColumn<>("ФИО");

        nameColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getFullName()));

        TableColumn<Customer, String> phoneColumn =
                new TableColumn<>("Телефон");

        phoneColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getPhone()));

        TableColumn<Customer, String> emailColumn =
                new TableColumn<>("Email");

        emailColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getEmail()));

        TableColumn<Customer, String> documentColumn =
                new TableColumn<>("Документ");

        documentColumn.setCellValueFactory(cell ->
                textValue(cell.getValue().getDocumentReference()));

        customerTable.getColumns().addAll(
                idColumn,
                nameColumn,
                phoneColumn,
                emailColumn,
                documentColumn
        );

        customerTable.setItems(filteredCustomers);

        customerTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        customerTable.setPlaceholder(
                new Label("Покупатели не найдены.")
        );
    }

    private void createContent() {
        searchField.setPromptText(
                "Поиск по ФИО, телефону, email или документу"
        );

        HBox toolbar = new HBox(
                10,
                refreshButton,
                createButton,
                editButton
        );

        VBox content = new VBox(
                12,
                searchField,
                toolbar,
                customerTable,
                statusLabel
        );

        content.setPadding(new Insets(10));

        VBox.setVgrow(customerTable, Priority.ALWAYS);

        getDialogPane().setContent(content);
    }

    private void configureActions() {
        refreshButton.setOnAction(event -> loadCustomers());

        createButton.setOnAction(event ->
                openCustomerForm(null)
        );

        editButton.setOnAction(event ->
                openCustomerForm(
                        customerTable.getSelectionModel().getSelectedItem()
                )
        );

        editButton.setDisable(true);

        customerTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) ->
                        editButton.setDisable(newValue == null)
                );

        searchField.textProperty().addListener(
                (observable, oldValue, newValue) ->
                        applySearch(newValue)
        );
    }

    private void applySearch(String value) {
        String query = value == null
                ? ""
                : value.trim().toLowerCase();

        filteredCustomers.setPredicate(customer -> {
            if (query.isEmpty()) {
                return true;
            }

            return contains(customer.getFullName(), query)
                    || contains(customer.getPhone(), query)
                    || contains(customer.getEmail(), query)
                    || contains(customer.getDocumentReference(), query);
        });
    }

    private boolean contains(String value, String query) {
        return value != null
                && value.toLowerCase().contains(query);
    }

    private void loadCustomers() {
        setBusy(true);
        statusLabel.setText("Загрузка покупателей...");

        Task<List<Customer>> task = new Task<>() {
            @Override
            protected List<Customer> call() throws Exception {
                Response response =
                        authService.sendAuthenticatedRequest(
                                RequestType.GET_CUSTOMERS,
                                null
                        );

                if (response.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(response.getMessage());
                }

                return convertCustomers(response);
            }
        };

        task.setOnSucceeded(event -> {
            customers.setAll(task.getValue());
            setBusy(false);

            statusLabel.setText(
                    "Загружено покупателей: " + customers.size()
            );
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText(
                    "Ошибка загрузки покупателей."
            );

            showError(error == null
                    ? "Не удалось загрузить покупателей."
                    : error.getMessage());
        });

        Thread thread = new Thread(task, "customer-load-thread");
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

    private void openCustomerForm(Customer selectedCustomer) {
        boolean editing = selectedCustomer != null;

        Dialog<CustomerFormData> dialog = new Dialog<>();

        dialog.setTitle(editing
                ? "Редактирование покупателя"
                : "Новый покупатель");

        dialog.setHeaderText(editing
                ? "Изменение сведений о покупателе"
                : "Регистрация нового покупателя");

        ButtonType saveType = new ButtonType(
                "Сохранить",
                ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
                saveType,
                ButtonType.CANCEL
        );

        TextField nameField = new TextField();
        TextField phoneField = new TextField();
        TextField emailField = new TextField();
        TextField documentField = new TextField();

        nameField.setPromptText("ФИО покупателя");
        phoneField.setPromptText("Телефон");
        emailField.setPromptText("Email (необязательно)");
        documentField.setPromptText("Реквизиты документа");

        nameField.setMaxWidth(Double.MAX_VALUE);
        phoneField.setMaxWidth(Double.MAX_VALUE);
        emailField.setMaxWidth(Double.MAX_VALUE);
        documentField.setMaxWidth(Double.MAX_VALUE);

        if (editing) {
            nameField.setText(selectedCustomer.getFullName());
            phoneField.setText(selectedCustomer.getPhone());
            emailField.setText(selectedCustomer.getEmail());
            documentField.setText(
                    selectedCustomer.getDocumentReference()
            );
        }

        VBox form = new VBox(
                10,
                new Label("ФИО *"),
                nameField,
                new Label("Телефон *"),
                phoneField,
                new Label("Email"),
                emailField,
                new Label("Документ"),
                documentField
        );

        form.setPadding(new Insets(12));
        form.setPrefWidth(420);

        dialog.getDialogPane().setContent(form);

        Button saveButton = (Button) dialog.getDialogPane()
                .lookupButton(saveType);

        saveButton.addEventFilter(
                javafx.event.ActionEvent.ACTION,
                event -> {
                    String validationError = validateForm(
                            nameField.getText(),
                            phoneField.getText(),
                            emailField.getText(),
                            documentField.getText()
                    );

                    if (validationError != null) {
                        event.consume();
                        showError(validationError);
                    }
                }
        );

        dialog.setResultConverter(button -> {
            if (button != saveType) {
                return null;
            }

            return new CustomerFormData(
                    nameField.getText().trim(),
                    phoneField.getText().trim(),
                    normalizeOptional(emailField.getText()),
                    normalizeOptional(documentField.getText())
            );
        });

        Optional<CustomerFormData> result = dialog.showAndWait();

        result.ifPresent(data ->
                saveCustomer(selectedCustomer, data)
        );
    }

    private String validateForm(
            String fullName,
            String phone,
            String email,
            String document
    ) {
        if (fullName == null || fullName.isBlank()) {
            return "Введите ФИО покупателя.";
        }

        if (fullName.trim().length() > MAX_NAME_LENGTH) {
            return "ФИО не должно превышать 200 символов.";
        }

        if (phone == null || phone.isBlank()) {
            return "Введите телефон покупателя.";
        }

        if (phone.trim().length() > MAX_PHONE_LENGTH) {
            return "Телефон не должен превышать 30 символов.";
        }

        if (email != null && email.trim().length() > MAX_EMAIL_LENGTH) {
            return "Email не должен превышать 100 символов.";
        }

        if (document != null
                && document.trim().length() > MAX_DOCUMENT_LENGTH) {
            return "Документ не должен превышать 255 символов.";
        }

        return null;
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }

    private void saveCustomer(
            Customer selectedCustomer,
            CustomerFormData data
    ) {
        boolean editing = selectedCustomer != null;

        setBusy(true);
        statusLabel.setText("Сохранение покупателя...");

        Task<Customer> task = new Task<>() {
            @Override
            protected Customer call() throws Exception {
                Response response;

                if (editing) {
                    UpdateCustomerData request =
                            new UpdateCustomerData(
                                    selectedCustomer.getCustomerId(),
                                    data.fullName(),
                                    data.phone(),
                                    data.email(),
                                    data.documentReference()
                            );

                    response = authService.sendAuthenticatedRequest(
                            RequestType.UPDATE_CUSTOMER,
                            request
                    );
                } else {
                    CreateCustomerData request =
                            new CreateCustomerData(
                                    data.fullName(),
                                    data.phone(),
                                    data.email(),
                                    data.documentReference()
                            );

                    response = authService.sendAuthenticatedRequest(
                            RequestType.CREATE_CUSTOMER,
                            request
                    );
                }

                if (response.getStatus() != ResponseStatus.SUCCESS) {
                    throw new IllegalStateException(response.getMessage());
                }

                if (!(response.getPayload() instanceof Customer customer)) {
                    throw new IllegalStateException(
                            "Сервер вернул некорректные данные покупателя."
                    );
                }

                return customer;
            }
        };

        task.setOnSucceeded(event -> {
            setBusy(false);

            statusLabel.setText(editing
                    ? "Данные покупателя обновлены."
                    : "Покупатель успешно создан.");

            loadCustomers();
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable error = task.getException();

            statusLabel.setText("Ошибка сохранения покупателя.");

            showError(error == null
                    ? "Не удалось сохранить покупателя."
                    : error.getMessage());
        });

        Thread thread = new Thread(task, "customer-save-thread");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        refreshButton.setDisable(busy);
        createButton.setDisable(busy);

        editButton.setDisable(
                busy || customerTable.getSelectionModel()
                        .getSelectedItem() == null
        );

        searchField.setDisable(busy);
    }

    private ReadOnlyStringWrapper textValue(Object value) {
        return new ReadOnlyStringWrapper(
                value == null ? "" : value.toString()
        );
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);

        alert.setTitle("Ошибка");
        alert.setHeaderText("Операция с покупателем не выполнена.");
        alert.setContentText(
                message == null || message.isBlank()
                        ? "Неизвестная ошибка."
                        : message
        );

        alert.showAndWait();
    }

    private record CustomerFormData(
            String fullName,
            String phone,
            String email,
            String documentReference
    ) {
    }
}
