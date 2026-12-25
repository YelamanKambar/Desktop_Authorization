package com.example.authapp.ui;

import com.example.authapp.app.SceneManager;
import com.example.authapp.exception.ErrorHandler;
import com.example.authapp.model.UserSession;
import com.example.authapp.service.AuthService;
import com.example.authapp.service.SessionManager;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class MainController {

    private static final DateTimeFormatter EXPIRY_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    @FXML private BorderPane mainRoot;
    @FXML private Label userNameLabel;
    @FXML private Label userEmailLabel;
    @FXML private Label roleBadgeLabel;
    @FXML private Label sessionExpiryLabel;
    @FXML private Button dashboardNavButton;
    @FXML private Button adminNavButton;
    @FXML private Button logoutButton;
    @FXML private StackPane contentContainer;
    @FXML private VBox dashboardView;

    private SceneManager sceneManager;
    private AuthService authService;
    private SessionManager sessionManager;

    public void init(SceneManager sceneManager, AuthService authService, SessionManager sessionManager) {
        this.sceneManager = sceneManager;
        this.authService = authService;
        this.sessionManager = sessionManager;

        UserSession session = sessionManager.requireAuthenticated();
        userNameLabel.setText(session.username());
        userEmailLabel.setText(session.email());
        roleBadgeLabel.setText(session.role().getAuthority());
        roleBadgeLabel.getStyleClass().removeAll("badge-admin", "badge-user");
        roleBadgeLabel.getStyleClass().add(session.isAdmin() ? "badge-admin" : "badge-user");
        sessionExpiryLabel.setText("Сессия активна до: " + EXPIRY_FORMATTER.format(session.expiresAt()));

        boolean isAdmin = session.isAdmin();
        adminNavButton.setVisible(isAdmin);
        adminNavButton.setManaged(isAdmin);

        // Горячая клавиша Ctrl+Shift+A позволяет напрямую проверить защиту AdminView для роли USER
        mainRoot.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.getAccelerators().put(
                        new KeyCodeCombination(KeyCode.A, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN),
                        this::handleOpenAdmin
                );
            }
        });

        handleOpenDashboard();
    }

    @FXML
    private void handleOpenDashboard() {
        contentContainer.getChildren().setAll(dashboardView);
        setActiveNav(dashboardNavButton);
    }

    @FXML
    private void handleOpenAdmin() {
        try {
            Parent adminView = sceneManager.loadAdminView();
            contentContainer.getChildren().setAll(adminView);
            setActiveNav(adminNavButton);
        } catch (Exception ex) {
            ErrorHandler.handle(ex, null, sceneManager::handleUnauthorized);
        }
    }

    @FXML
    private void handleLogout() {
        logoutButton.setDisable(true);
        authService.logoutAsync()
                .thenRun(() -> Platform.runLater(() ->
                        sceneManager.showLogin("Вы успешно вышли из аккаунта.", null)))
                .exceptionally(ex -> {
                    Platform.runLater(() -> {
                        logoutButton.setDisable(false);
                        sceneManager.showLogin(null, "Сессия очищена локально.");
                    });
                    ErrorHandler.handle(ex, null, sceneManager::handleUnauthorized);
                    return null;
                });
    }

    private void setActiveNav(Button active) {
        dashboardNavButton.getStyleClass().remove("nav-btn-active");
        adminNavButton.getStyleClass().remove("nav-btn-active");
        if (!active.getStyleClass().contains("nav-btn-active")) {
            active.getStyleClass().add("nav-btn-active");
        }
    }
}
