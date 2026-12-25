package com.example.authapp.app;

import com.example.authapp.exception.AuthException;
import com.example.authapp.exception.ErrorHandler;
import com.example.authapp.model.AuthResult;
import com.example.authapp.service.AuthService;
import com.example.authapp.service.SessionManager;
import com.example.authapp.ui.AdminController;
import com.example.authapp.ui.LoginController;
import com.example.authapp.ui.MainController;
import com.example.authapp.ui.RegisterController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

public class SceneManager {

    private static final String CSS_PATH = "/css/styles.css";

    private final Stage primaryStage;
    private final AuthService authService;
    private final SessionManager sessionManager;

    public SceneManager(Stage primaryStage, AuthService authService, SessionManager sessionManager) {
        this.primaryStage = primaryStage;
        this.authService = authService;
        this.sessionManager = sessionManager;
    }

    public void startApplication() {
        showLoadingSplash();
        authService.initializeAndAutoLoginAsync()
                .thenAccept(this::handleStartupAuthResult)
                .exceptionally(ex -> {
                    ErrorHandler.handle(ex, null, this::handleUnauthorized);
                    Platform.runLater(() -> showLogin(null, "Не удалось восстановить сессию."));
                    return null;
                });
    }

    private void handleStartupAuthResult(AuthResult result) {
        Platform.runLater(() -> {
            if (result.success() && result.session() != null) {
                showMainShell();
            } else if (result.statusCode() == 401
                    && result.message() != null
                    && !result.message().equals("Активная сессия отсутствует.")) {
                showLogin(null, result.message());
            } else {
                showLogin(null, null);
            }
        });
    }

    private void showLoadingSplash() {
        ProgressIndicator indicator = new ProgressIndicator();
        indicator.setMaxSize(42, 42);
        Label label = new Label("Проверка сохранённой сессии...");
        label.getStyleClass().add("subtitle-label");

        VBox root = new VBox(16, indicator, label);
        root.setAlignment(Pos.CENTER);
        root.getStyleClass().add("root-pane");

        Scene scene = new Scene(root, 480, 320);
        applyStylesheet(scene);
        primaryStage.setTitle("Auth Desktop");
        primaryStage.setScene(scene);
        primaryStage.setResizable(false);
        primaryStage.show();
    }

    public void showLogin(String infoMessage, String errorMessage) {
        FXMLLoader loader = createLoader("/fxml/login.fxml");
        Parent root = loadRoot(loader);
        LoginController controller = loader.getController();
        controller.init(this, authService, infoMessage, errorMessage);

        setScene(root, 480, 560, "Вход в систему", false);
    }

    public void showRegister() {
        FXMLLoader loader = createLoader("/fxml/register.fxml");
        Parent root = loadRoot(loader);
        RegisterController controller = loader.getController();
        controller.init(this, authService);

        setScene(root, 500, 660, "Регистрация аккаунта", false);
    }

    public void showMainShell() {
        if (!sessionManager.isAuthenticated()) {
            showLogin(null, "Для продолжения выполните вход.");
            return;
        }

        FXMLLoader loader = createLoader("/fxml/main.fxml");
        Parent root = loadRoot(loader);
        MainController controller = loader.getController();
        controller.init(this, authService, sessionManager);

        setScene(root, 980, 640, "Рабочее пространство — Auth Desktop", true);
    }

    /**
     * Загружает AdminView только при наличии подтверждённой роли ROLE_ADMIN.
     * При прямом вызове без прав выбрасывает AuthException(403).
     */
    public Parent loadAdminView() {
        sessionManager.requireAdmin();

        FXMLLoader loader = createLoader("/fxml/admin.fxml");
        Parent root = loadRoot(loader);
        AdminController controller = loader.getController();
        controller.init(this, authService, sessionManager);
        return root;
    }

    public void handleUnauthorized(String reason) {
        authService.clearLocalSession();
        Platform.runLater(() -> showLogin(null, reason != null ? reason : "Сессия истекла (401)."));
    }

    private FXMLLoader createLoader(String fxmlPath) {
        URL resource = Objects.requireNonNull(getClass().getResource(fxmlPath),
                "Не найден FXML-ресурс: " + fxmlPath);
        return new FXMLLoader(resource);
    }

    private Parent loadRoot(FXMLLoader loader) {
        try {
            return loader.load();
        } catch (IOException e) {
            throw new AuthException(500, "Ошибка загрузки интерфейса: " + loader.getLocation(), e);
        }
    }

    private void setScene(Parent root, double width, double height, String title, boolean resizable) {
        Scene scene = new Scene(root, width, height);
        applyStylesheet(scene);
        primaryStage.setTitle(title);
        primaryStage.setScene(scene);
        primaryStage.setResizable(resizable);
        primaryStage.centerOnScreen();
    }

    private void applyStylesheet(Scene scene) {
        URL cssUrl = Objects.requireNonNull(getClass().getResource(CSS_PATH),
                "Не найден CSS-ресурс: " + CSS_PATH);
        scene.getStylesheets().add(cssUrl.toExternalForm());
    }
}
