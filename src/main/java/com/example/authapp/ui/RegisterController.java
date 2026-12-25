package com.example.authapp.ui;

import com.example.authapp.app.SceneManager;
import com.example.authapp.exception.AuthException;
import com.example.authapp.exception.ErrorHandler;
import com.example.authapp.service.AuthService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;

public class RegisterController {

    @FXML private TextField usernameField;
    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private Button registerButton;
    @FXML private Hyperlink backToLoginLink;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private Label errorBanner;

    private SceneManager sceneManager;
    private AuthService authService;

    @FXML
    private void initialize() {
        hideError();
        setLoading(false);
        usernameField.textProperty().addListener((o, a, b) -> clearFieldErrors());
        emailField.textProperty().addListener((o, a, b) -> clearFieldErrors());
        passwordField.textProperty().addListener((o, a, b) -> clearFieldErrors());
        confirmPasswordField.textProperty().addListener((o, a, b) -> clearFieldErrors());
    }

    public void init(SceneManager sceneManager, AuthService authService) {
        this.sceneManager = sceneManager;
        this.authService = authService;
    }

    @FXML
    private void handleRegister() {
        hideError();
        clearFieldErrors();

        String username = usernameField.getText();
        String email = emailField.getText();
        String password = passwordField.getText();
        String confirmPassword = confirmPasswordField.getText();

        try {
            AuthService.validateRegistrationInputs(username, email, password, confirmPassword);
        } catch (AuthException validationEx) {
            highlightRelevantField(validationEx.getMessage());
            showError(validationEx.getMessage());
            return;
        }

        setLoading(true);
        authService.registerAsync(username, email, password, confirmPassword)
                .thenAccept(result -> Platform.runLater(() -> {
                    setLoading(false);
                    if (result.success()) {
                        sceneManager.showLogin(result.message(), null);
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
    private void handleBackToLogin() {
        sceneManager.showLogin(null, null);
    }

    private void highlightRelevantField(String message) {
        String lower = message.toLowerCase();
        if (lower.contains("имя")) {
            usernameField.getStyleClass().add("input-error");
        } else if (lower.contains("почт") || lower.contains("email")) {
            emailField.getStyleClass().add("input-error");
        } else if (lower.contains("совпада")) {
            confirmPasswordField.getStyleClass().add("input-error");
        } else if (lower.contains("парол")) {
            passwordField.getStyleClass().add("input-error");
        }
    }

    private void clearFieldErrors() {
        usernameField.getStyleClass().remove("input-error");
        emailField.getStyleClass().remove("input-error");
        passwordField.getStyleClass().remove("input-error");
        confirmPasswordField.getStyleClass().remove("input-error");
    }

    private void setLoading(boolean loading) {
        registerButton.setDisable(loading);
        backToLoginLink.setDisable(loading);
        usernameField.setDisable(loading);
        emailField.setDisable(loading);
        passwordField.setDisable(loading);
        confirmPasswordField.setDisable(loading);
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
    }

    private void showError(String message) {
        errorBanner.setText(message);
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);
    }

    private void hideError() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
    }
}
