package com.example.authapp.ui;

import com.example.authapp.app.SceneManager;
import com.example.authapp.exception.ErrorHandler;
import com.example.authapp.service.AuthService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;

public class LoginController {

    @FXML private TextField identifierField;
    @FXML private PasswordField passwordField;
    @FXML private CheckBox rememberMeCheckBox;
    @FXML private Button loginButton;
    @FXML private Hyperlink registerLink;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private Label errorBanner;
    @FXML private Label successBanner;

    private SceneManager sceneManager;
    private AuthService authService;

    @FXML
    private void initialize() {
        hideBanners();
        setLoading(false);
        identifierField.textProperty().addListener((obs, oldV, newV) -> clearInputErrorStyle());
        passwordField.textProperty().addListener((obs, oldV, newV) -> clearInputErrorStyle());
    }

    public void init(SceneManager sceneManager,
                     AuthService authService,
                     String infoMessage,
                     String errorMessage) {
        this.sceneManager = sceneManager;
        this.authService = authService;

        if (infoMessage != null && !infoMessage.isBlank()) {
            showSuccess(infoMessage);
        }
        if (errorMessage != null && !errorMessage.isBlank()) {
            showError(errorMessage);
        }
    }

    @FXML
    private void handleLogin() {
        hideBanners();
        String identifier = identifierField.getText();
        String password = passwordField.getText();
        boolean rememberMe = rememberMeCheckBox.isSelected();

        if (identifier == null || identifier.isBlank()) {
            markInvalid(identifierField);
            showError("Введите email или имя пользователя.");
            return;
        }
        if (password == null || password.isEmpty()) {
            markInvalid(passwordField);
            showError("Введите пароль.");
            return;
        }

        setLoading(true);
        authService.loginAsync(identifier, password, rememberMe)
                .thenAccept(result -> Platform.runLater(() -> {
                    setLoading(false);
                    if (result.success()) {
                        sceneManager.showMainShell();
                    } else {
                        showError(result.message());
                    }
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> setLoading(false));
                    ErrorHandler.handle(ex, this::showError, null);
                    return null;
                });
    }

    @FXML
    private void handleGoToRegister() {
        sceneManager.showRegister();
    }

    private void setLoading(boolean loading) {
        loginButton.setDisable(loading);
        registerLink.setDisable(loading);
        identifierField.setDisable(loading);
        passwordField.setDisable(loading);
        rememberMeCheckBox.setDisable(loading);
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
    }

    private void showError(String message) {
        successBanner.setVisible(false);
        successBanner.setManaged(false);
        errorBanner.setText(message);
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);
    }

    private void showSuccess(String message) {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        successBanner.setText(message);
        successBanner.setVisible(true);
        successBanner.setManaged(true);
    }

    private void hideBanners() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        successBanner.setVisible(false);
        successBanner.setManaged(false);
    }

    private void markInvalid(TextField field) {
        if (!field.getStyleClass().contains("input-error")) {
            field.getStyleClass().add("input-error");
        }
    }

    private void clearInputErrorStyle() {
        identifierField.getStyleClass().remove("input-error");
        passwordField.getStyleClass().remove("input-error");
    }
}
