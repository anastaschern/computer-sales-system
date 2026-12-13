
package by.bsuir.computersales.client.view;

import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.common.dto.CreateUserData;
import by.bsuir.computersales.common.dto.UpdateUserData;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.common.protocol.ResponseStatus;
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
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UsersDialog extends Dialog<Void> {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ClientAuthService authService;
    private final Long currentUserId;

    private final ObservableList<User> users =
            FXCollections.observableArrayList();

    private final TableView<User> userTable = new TableView<>();

    private final Button refreshButton = new Button("Обновить");
    private final Button createButton = new Button("Добавить");
    private final Button editButton = new Button("Изменить");
    private final Button blockButton = new Button("Заблокировать");

    private final Label statusLabel = new Label("Загрузка пользователей...");

    public UsersDialog(ClientAuthService authService) {
        if (authService == null || !authService.isAuthenticated()) {
            throw new IllegalArgumentException(
                    "Необходима авторизация."
            );
        }

        User currentUser = authService.getCurrentUser();

        if (currentUser == null
                || currentUser.getRole() == null
                || currentUser.getRole().getRoleType() != RoleType.ADMIN) {
            throw new IllegalArgumentException(
                    "Управление пользователями доступно только администратору."
            );
        }

        this.authService = authService;
        this.currentUserId = currentUser.getUserId();

        setTitle("Управление пользователями");
        setHeaderText("Создание, редактирование и блокировка учётных записей");
        setResizable(true);

        createTable();
        createButtons();
        createLayout();

        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(850, 520);

        setOnShown(event -> loadUsers());
    }

    private void createTable() {
        userTable.setItems(users);
        userTable.setPlaceholder(
                new Label("Пользователи не найдены.")
        );
        userTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        TableColumn<User, String> idColumn =
                createColumn("ID", user ->
                        String.valueOf(user.getUserId()));

        TableColumn<User, String> loginColumn =
                createColumn("Логин", User::getLogin);

        TableColumn<User, String> roleColumn =
                createColumn("Роль", user ->
                        user.getRole() == null
                                ? ""
                                : user.getRole().getDescription());

        TableColumn<User, String> activeColumn =
                createColumn("Статус", user ->
                        user.isActive() ? "Активен" : "Заблокирован");

        TableColumn<User, String> dateColumn =
                createColumn("Дата создания", user ->
                        user.getCreatedAt() == null
                                ? ""
                                : user.getCreatedAt().format(DATE_FORMAT));

        userTable.getColumns().addAll(
                idColumn,
                loginColumn,
                roleColumn,
                activeColumn,
                dateColumn
        );

        userTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) ->
                        updateButtons());
    }

    private TableColumn<User, String> createColumn(
            String title,
            java.util.function.Function<User, String> mapper
    ) {
        TableColumn<User, String> column = new TableColumn<>(title);

        column.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(
                        mapper.apply(cell.getValue())
                )
        );

        return column;
    }

    private void createButtons() {
        refreshButton.setOnAction(event -> loadUsers());
        createButton.setOnAction(event -> showCreateDialog());
        editButton.setOnAction(event -> showEditDialog());
        blockButton.setOnAction(event -> blockSelectedUser());

        editButton.setDisable(true);
        blockButton.setDisable(true);
    }

    private void createLayout() {
        HBox buttons = new HBox(
                8,
                refreshButton,
                createButton,
                editButton,
                blockButton
        );

        VBox content = new VBox(
                12,
                buttons,
                userTable,
                statusLabel
        );

        content.setPadding(new Insets(10));

        getDialogPane().setContent(content);
    }

    private void updateButtons() {
        User selected = userTable.getSelectionModel()
                .getSelectedItem();

        editButton.setDisable(selected == null);

        blockButton.setDisable(
                selected == null
                        || !selected.isActive()
                        || selected.getUserId().equals(currentUserId)
        );
    }

    private void loadUsers() {
        setBusy(true);
        statusLabel.setText("Загрузка пользователей...");

        executeRequest(
                RequestType.GET_USERS,
                null,
                response -> {
                    Object payload = response.getPayload();

                    if (!(payload instanceof List<?> list)) {
                        showError("Сервер вернул некорректный список пользователей.");
                        return;
                    }

                    List<User> loadedUsers = new ArrayList<>();

                    for (Object item : list) {
                        if (!(item instanceof User user)) {
                            showError("Получены некорректные данные пользователя.");
                            return;
                        }

                        loadedUsers.add(user);
                    }

                    users.setAll(loadedUsers);
                    statusLabel.setText(
                            "Всего пользователей: " + users.size()
                    );
                    updateButtons();
                }
        );
    }

    private void showCreateDialog() {
        UserForm form = showUserForm(
                "Создание пользователя",
                null
        );

        if (form == null) {
            return;
        }

        try {
            CreateUserData data = new CreateUserData(
                    form.login(),
                    form.password(),
                    form.role()
            );

            executeRequest(
                    RequestType.CREATE_USER,
                    data,
                    response -> {
                        showInfo("Пользователь успешно создан.");
                        loadUsers();
                    }
            );
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
    }

    private void showEditDialog() {
        User selected = userTable.getSelectionModel()
                .getSelectedItem();

        if (selected == null) {
            return;
        }

        UserForm form = showUserForm(
                "Редактирование пользователя",
                selected
        );

        if (form == null) {
            return;
        }

        try {
            UpdateUserData data = new UpdateUserData(
                    selected.getUserId(),
                    form.login(),
                    form.role(),
                    form.password()
            );

            executeRequest(
                    RequestType.UPDATE_USER,
                    data,
                    response -> {
                        showInfo("Данные пользователя обновлены.");
                        loadUsers();
                    }
            );
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
    }

    private UserForm showUserForm(
            String title,
            User selected
    ) {
        Dialog<UserForm> dialog = new Dialog<>();

        dialog.setTitle(title);
        dialog.setHeaderText(
                selected == null
                        ? "Введите данные новой учётной записи"
                        : "Измените данные учётной записи"
        );

        ButtonType saveButton = new ButtonType(
                "Сохранить",
                ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
                saveButton,
                ButtonType.CANCEL
        );

        TextField loginField = new TextField(
                selected == null ? "" : selected.getLogin()
        );

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText(
                selected == null
                        ? "Введите пароль"
                        : "Оставьте пустым, чтобы не менять"
        );

        ComboBox<RoleType> roleBox = new ComboBox<>(
                FXCollections.observableArrayList(RoleType.values())
        );

        roleBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(RoleType role) {
                return role == null ? "" : getRoleLabel(role);
            }

            @Override
            public RoleType fromString(String value) {
                return null;
            }
        });

        if (selected == null) {
            roleBox.getSelectionModel().select(RoleType.SALES_MANAGER);
        } else if (selected.getRole() != null) {
            roleBox.getSelectionModel().select(
                    selected.getRole().getRoleType()
            );
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(12);
        grid.setPadding(new Insets(15));

        grid.addRow(0, new Label("Логин:"), loginField);
        grid.addRow(1, new Label("Пароль:"), passwordField);
        grid.addRow(2, new Label("Роль:"), roleBox);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane()
                .lookupButton(saveButton)
                .addEventFilter(
                        javafx.event.ActionEvent.ACTION,
                        event -> {
                            String login = loginField.getText().trim();
                            String password = passwordField.getText();

                            if (login.isBlank()) {
                                event.consume();
                                showError("Введите логин.");
                                return;
                            }

                            if (selected == null && password.isBlank()) {
                                event.consume();
                                showError("Введите пароль.");
                                return;
                            }

                            if (roleBox.getValue() == null) {
                                event.consume();
                                showError("Выберите роль.");
                            }
                        }
                );
        dialog.setResultConverter(button -> {
            if (button != saveButton) {
                return null;
            }

            String login = loginField.getText().trim();
            String password = passwordField.getText();

            if (login.isBlank()) {
                showError("Введите логин.");
                return null;
            }

            if (selected == null && password.isBlank()) {
                showError("Введите пароль.");
                return null;
            }

            if (roleBox.getValue() == null) {
                showError("Выберите роль.");
                return null;
            }

            return new UserForm(
                    login,
                    password.isBlank() ? null : password,
                    roleBox.getValue()
            );
        });

        Optional<UserForm> result = dialog.showAndWait();
        return result.orElse(null);
    }

    private void blockSelectedUser() {
        User selected = userTable.getSelectionModel()
                .getSelectedItem();

        if (selected == null) {
            return;
        }

        if (selected.getUserId().equals(currentUserId)) {
            showError("Нельзя заблокировать собственную учётную запись.");
            return;
        }

        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Блокировка пользователя");
        confirmation.setHeaderText("Заблокировать пользователя?");
        confirmation.setContentText(
                "Учётная запись «" + selected.getLogin()
                        + "» будет деактивирована. "
                        + "Его активные сессии будут завершены."
        );

        Optional<ButtonType> result = confirmation.showAndWait();

        if (result.isEmpty()
                || result.get() != ButtonType.OK) {
            return;
        }

        executeRequest(
                RequestType.BLOCK_USER,
                selected.getUserId(),
                response -> {
                    showInfo("Пользователь заблокирован.");
                    loadUsers();
                }
        );
    }

    private void executeRequest(
            RequestType requestType,
            Serializable payload,
            java.util.function.Consumer<Response> onSuccess
    ) {
        setBusy(true);

        Task<Response> task = new Task<>() {
            @Override
            protected Response call() throws Exception {
                return authService.sendAuthenticatedRequest(
                        requestType,
                        payload
                );
            }
        };

        task.setOnSucceeded(event -> {
            setBusy(false);

            Response response = task.getValue();

            if (response == null
                    || response.getStatus() != ResponseStatus.SUCCESS) {
                showError(
                        response == null
                                ? "Сервер не вернул ответ."
                                : response.getMessage()
                );
                return;
            }

            onSuccess.accept(response);
        });

        task.setOnFailed(event -> {
            setBusy(false);

            Throwable exception = task.getException();

            showError(
                    exception == null
                            ? "Не удалось выполнить запрос."
                            : exception.getMessage()
            );
        });

        Thread thread = new Thread(
                task,
                "users-dialog-request"
        );
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        refreshButton.setDisable(busy);
        createButton.setDisable(busy);

        if (busy) {
            editButton.setDisable(true);
            blockButton.setDisable(true);
        } else {
            updateButtons();
        }
    }

    private String getRoleLabel(RoleType role) {
        return switch (role) {
            case ADMIN -> "Администратор";
            case SALES_MANAGER -> "Менеджер по продажам";
            case INSTALLMENT_SPECIALIST -> "Специалист по рассрочке";
        };
    }

    private void showInfo(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Управление пользователями");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка");
        alert.setHeaderText("Не удалось выполнить операцию");
        alert.setContentText(
                message == null || message.isBlank()
                        ? "Произошла неизвестная ошибка."
                        : message
        );
        alert.showAndWait();
    }

    private record UserForm(
            String login,
            String password,
            RoleType role
    ) {
    }
}
