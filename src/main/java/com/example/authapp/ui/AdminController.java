package com.example.authapp.ui;

import com.example.authapp.app.SceneManager;
import com.example.authapp.exception.ErrorHandler;
import com.example.authapp.model.UserSummary;
import com.example.authapp.service.AuthService;
import com.example.authapp.service.SessionManager;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

public class AdminController {

    @FXML private TableView<UserSummary> usersTable;
    @FXML private TableColumn<UserSummary, Long> idColumn;
    @FXML private TableColumn<UserSummary, String> usernameColumn;
    @FXML private TableColumn<UserSummary, String> emailColumn;
    @FXML private TableColumn<UserSummary, String> roleColumn;
    @FXML private TableColumn<UserSummary, String> createdColumn;
    @FXML private TableColumn<UserSummary, Integer> sessionsColumn;
    @FXML private Button refreshButton;
    @FXML private Button revokeSessionsButton;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private Label statusBanner;

    private SceneManager sceneManager;
    private AuthService authService;

    @FXML
    private void initialize() {
        idColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().id()));
        usernameColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().username()));
        emailColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().email()));
        roleColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().role().getAuthority()));
        createdColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().createdAt()));
        sessionsColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().activeSessions()));

        revokeSessionsButton.disableProperty().bind(usersTable.getSelectionModel().selectedItemProperty().isNull());
        hideStatus();
        setLoading(false);
    }

    public void init(SceneManager sceneManager, AuthService authService, SessionManager sessionManager) {
        // Повторная проверка прав на уровне контроллера (defense-in-depth)
        sessionManager.requireAdmin();
        this.sceneManager = sceneManager;
        this.authService = authService;
        handleRefresh();
    }

    @FXML
    private void handleRefresh() {
        hideStatus();
        setLoading(true);
        authService.fetchAllUsersAsync()
                .thenAccept(users -> Platform.runLater(() -> {
                    setLoading(false);
                    usersTable.setItems(FXCollections.observableArrayList(users));
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> setLoading(false));
                    ErrorHandler.handle(ex, this::showStatusError, sceneManager::handleUnauthorized);
                    return null;
                });
    }

    @FXML
    private void handleRevokeSelectedSessions() {
        UserSummary selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        hideStatus();
        setLoading(true);
        authService.revokeUserSessionsAsync(selected.id())
                .thenRun(() -> Platform.runLater(() -> {
                    showStatusSuccess("Все сессии пользователя " + selected.username() + " отозваны.");
                    handleRefresh();
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> setLoading(false));
                    ErrorHandler.handle(ex, this::showStatusError, sceneManager::handleUnauthorized);
                    return null;
                });
    }

    private void setLoading(boolean loading) {
        refreshButton.setDisable(loading);
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
    }

    private void showStatusSuccess(String message) {
        statusBanner.getStyleClass().remove("error-banner");
        if (!statusBanner.getStyleClass().contains("success-banner")) {
            statusBanner.getStyleClass().add("success-banner");
        }
        statusBanner.setText(message);
        statusBanner.setVisible(true);
        statusBanner.setManaged(true);
    }

    private void showStatusError(String message) {
        statusBanner.getStyleClass().remove("success-banner");
        if (!statusBanner.getStyleClass().contains("error-banner")) {
            statusBanner.getStyleClass().add("error-banner");
        }
        statusBanner.setText(message);
        statusBanner.setVisible(true);
        statusBanner.setManaged(true);
    }

    private void hideStatus() {
        statusBanner.setVisible(false);
        statusBanner.setManaged(false);
    }
}
