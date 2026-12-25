package com.example.authapp.exception;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.DialogPane;

import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ErrorHandler {

    private static final Logger LOGGER = Logger.getLogger(ErrorHandler.class.getName());
    private static final String CSS_PATH = "/css/styles.css";

    private ErrorHandler() {
    }

    public static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    /**
     * Единая точка обработки ошибок из фоновых потоков и контроллеров.
     *
     * @param throwable      перехваченное исключение
     * @param bannerConsumer обработчик для отображения текста в UI-баннере (может быть null)
     * @param onUnauthorized callback при статусе 401 (сброс сессии и переход на LoginView)
     */
    public static void handle(Throwable throwable,
                              Consumer<String> bannerConsumer,
                              Consumer<String> onUnauthorized) {
        Throwable cause = unwrap(throwable);

        if (cause instanceof AuthException authEx) {
            LOGGER.log(Level.WARNING, "Auth error [{0}]: {1}",
                    new Object[]{authEx.getStatusCode(), authEx.getMessage()});

            if (authEx.isUnauthorized() && onUnauthorized != null) {
                Platform.runLater(() -> onUnauthorized.accept(authEx.getMessage()));
                return;
            }

            if (authEx.isForbidden()) {
                showAlert(Alert.AlertType.WARNING, "Доступ запрещён (403)", authEx.getMessage());
                if (bannerConsumer != null) {
                    Platform.runLater(() -> bannerConsumer.accept(authEx.getMessage()));
                }
                return;
            }

            if (bannerConsumer != null) {
                Platform.runLater(() -> bannerConsumer.accept(authEx.getMessage()));
            } else {
                showAlert(Alert.AlertType.ERROR, "Ошибка авторизации", authEx.getMessage());
            }
            return;
        }

        LOGGER.log(Level.SEVERE, "Непредвиденная ошибка приложения", cause);
        String fallbackMessage = "Произошла внутренняя ошибка: "
                + (cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName());

        if (bannerConsumer != null) {
            Platform.runLater(() -> bannerConsumer.accept(fallbackMessage));
        } else {
            showAlert(Alert.AlertType.ERROR, "Системная ошибка", fallbackMessage);
        }
    }

    public static void showAlert(Alert.AlertType type, String title, String content) {
        Platform.runLater(() -> {
            Alert alert = new Alert(type);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(content);

            DialogPane pane = alert.getDialogPane();
            var cssUrl = ErrorHandler.class.getResource(CSS_PATH);
            if (cssUrl != null) {
                pane.getStylesheets().add(Objects.requireNonNull(cssUrl).toExternalForm());
                pane.getStyleClass().add("dark-alert");
            }
            alert.showAndWait();
        });
    }
}
