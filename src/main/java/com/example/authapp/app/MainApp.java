package com.example.authapp.app;

import com.example.authapp.exception.ErrorHandler;
import com.example.authapp.service.AuthClient;
import com.example.authapp.service.AuthService;
import com.example.authapp.service.SessionManager;
import com.example.authapp.service.SqliteAuthClient;
import com.example.authapp.service.TokenStorage;
import javafx.application.Application;
import javafx.stage.Stage;

public class MainApp extends Application {

    private AuthService authService;

    @Override
    public void start(Stage primaryStage) {
        Thread.setDefaultUncaughtExceptionHandler(
                (thread, throwable) -> ErrorHandler.handle(throwable, null, null)
        );

        AuthClient authClient = new SqliteAuthClient();
        SessionManager sessionManager = new SessionManager();
        TokenStorage tokenStorage = new TokenStorage();

        this.authService = new AuthService(authClient, sessionManager, tokenStorage);
        SceneManager sceneManager = new SceneManager(primaryStage, authService, sessionManager);
        sceneManager.startApplication();
    }

    @Override
    public void stop() {
        if (authService != null) {
            authService.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
