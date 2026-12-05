
package by.bsuir.computersales.client;

import by.bsuir.computersales.client.controller.LoginController;
import by.bsuir.computersales.client.service.ClientAuthService;
import by.bsuir.computersales.client.view.LoginView;
import by.bsuir.computersales.client.view.MainView;
import by.bsuir.computersales.common.model.User;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import javafx.application.Application;

/**
 * Главный класс клиентского приложения.
 */
public class AppLauncher extends Application {

    private ClientAuthService authService;

    @Override
    public void start(Stage primaryStage) {
        authService = new ClientAuthService();

        showLoginScreen(primaryStage);

        primaryStage.setTitle(
                "Система учёта продаж компьютерной техники"
        );

        primaryStage.setMinWidth(900);
        primaryStage.setMinHeight(600);

        primaryStage.setOnCloseRequest(event -> {
            if (authService != null) {
                authService.close();
            }
        });

        primaryStage.show();
    }

    /**
     * Отображает форму авторизации.
     */
    private void showLoginScreen(Stage primaryStage) {
        LoginView loginView = new LoginView();

        new LoginController(
                loginView,
                authService,
                loginResult -> showMainScreen(primaryStage)
        );

        primaryStage.setScene(
                new Scene(loginView, 1000, 650)
        );
    }

    /**
     * Отображает главное окно после успешной авторизации.
     */
    private void showMainScreen(Stage primaryStage) {
        User currentUser = authService.getCurrentUser();

        if (currentUser == null) {
            showLoginScreen(primaryStage);
            return;
        }

        MainView mainView = new MainView(
                currentUser,
                authService
        );

        mainView.getLogoutButton().setOnAction(event -> {
            mainView.getLogoutButton().setDisable(true);

            try {
                authService.logout();
                showLoginScreen(primaryStage);

            } catch (Exception e) {
                mainView.getLogoutButton().setDisable(false);

                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setTitle("Ошибка выхода");
                alert.setHeaderText(
                        "Не удалось завершить пользовательскую сессию"
                );
                alert.setContentText(e.getMessage());
                alert.showAndWait();
            }
        });

        primaryStage.setScene(
                new Scene(mainView, 1100, 700)
        );
    }

    public static void main(String[] args) {
        launch(args);
    }
}
