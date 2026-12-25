package com.example.authapp.service;

import com.example.authapp.exception.AuthException;
import com.example.authapp.model.AuthResult;
import com.example.authapp.model.UserSession;
import com.example.authapp.model.UserSummary;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

public class AuthService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("^[A-Za-z0-9_.-]{3,32}$");
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final AuthClient authClient;
    private final SessionManager sessionManager;
    private final TokenStorage tokenStorage;
    private final ExecutorService executor;

    public AuthService(AuthClient authClient, SessionManager sessionManager, TokenStorage tokenStorage) {
        this.authClient = authClient;
        this.sessionManager = sessionManager;
        this.tokenStorage = tokenStorage;
        this.executor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "auth-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    public CompletableFuture<AuthResult> initializeAndAutoLoginAsync() {
        return CompletableFuture.supplyAsync(() -> {
            authClient.initialize();
            Optional<String> savedToken = tokenStorage.loadToken();
            if (savedToken.isEmpty()) {
                return AuthResult.unauthenticated();
            }

            try {
                AuthResult result = authClient.restoreSession(savedToken.get());
                if (result.success() && result.session() != null) {
                    sessionManager.setSession(result.session());
                    return result;
                }
                clearLocalSession();
                return AuthResult.unauthenticated();
            } catch (AuthException ex) {
                if (ex.isUnauthorized()) {
                    clearLocalSession();
                    return AuthResult.failure(401, ex.getMessage());
                }
                throw ex;
            }
        }, executor);
    }

    public CompletableFuture<AuthResult> loginAsync(String identifier, String password, boolean rememberMe) {
        return CompletableFuture.supplyAsync(() -> {
            validateLoginInputs(identifier, password);

            AuthResult result = authClient.login(identifier, password, rememberMe);
            if (result.success() && result.session() != null) {
                sessionManager.setSession(result.session());
                if (rememberMe) {
                    tokenStorage.saveToken(result.session().token());
                } else {
                    tokenStorage.clearToken();
                }
            }
            return result;
        }, executor);
    }

    public CompletableFuture<AuthResult> registerAsync(String username,
                                                       String email,
                                                       String password,
                                                       String confirmPassword) {
        return CompletableFuture.supplyAsync(() -> {
            validateRegistrationInputs(username, email, password, confirmPassword);
            return authClient.register(username, email, password);
        }, executor);
    }

    public CompletableFuture<Void> logoutAsync() {
        return CompletableFuture.runAsync(() -> {
            String token = sessionManager.getSession()
                    .map(UserSession::token)
                    .or(tokenStorage::loadToken)
                    .orElse(null);

            clearLocalSession();
            if (token != null) {
                authClient.logout(token);
            }
        }, executor);
    }

    public CompletableFuture<List<UserSummary>> fetchAllUsersAsync() {
        return CompletableFuture.supplyAsync(() -> {
            UserSession adminSession = sessionManager.requireAdmin();
            return authClient.findAllUsers(adminSession);
        }, executor);
    }

    public CompletableFuture<Void> revokeUserSessionsAsync(long userId) {
        return CompletableFuture.runAsync(() -> {
            UserSession adminSession = sessionManager.requireAdmin();
            authClient.revokeUserSessions(adminSession, userId);
        }, executor);
    }

    public void clearLocalSession() {
        sessionManager.clearSession();
        tokenStorage.clearToken();
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    public static void validateLoginInputs(String identifier, String password) {
        if (identifier == null || identifier.isBlank()) {
            throw new AuthException(400, "Введите email или имя пользователя.");
        }
        if (password == null || password.isEmpty()) {
            throw new AuthException(400, "Введите пароль.");
        }
    }

    public static void validateRegistrationInputs(String username,
                                                  String email,
                                                  String password,
                                                  String confirmPassword) {
        if (username == null || !USERNAME_PATTERN.matcher(username.trim()).matches()) {
            throw new AuthException(400,
                    "Имя пользователя должно содержать от 3 до 32 символов (латиница, цифры, . _ -).");
        }
        if (email == null || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new AuthException(400, "Введите корректный адрес электронной почты.");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AuthException(400,
                    "Пароль должен содержать не менее " + MIN_PASSWORD_LENGTH + " символов.");
        }
        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!hasUpper || !hasLower || !hasDigit) {
            throw new AuthException(400,
                    "Пароль должен включать заглавную букву, строчную букву и цифру.");
        }
        if (!password.equals(confirmPassword)) {
            throw new AuthException(400, "Введённые пароли не совпадают.");
        }
    }
}
