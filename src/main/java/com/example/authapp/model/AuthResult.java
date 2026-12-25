package com.example.authapp.model;

public record AuthResult(
        boolean success,
        int statusCode,
        String message,
        UserSession session
) {
    public static AuthResult success(UserSession session, String message) {
        return new AuthResult(true, 200, message, session);
    }

    public static AuthResult created(String message) {
        return new AuthResult(true, 201, message, null);
    }

    public static AuthResult failure(int statusCode, String message) {
        return new AuthResult(false, statusCode, message, null);
    }

    public static AuthResult unauthenticated() {
        return new AuthResult(false, 401, "Активная сессия отсутствует.", null);
    }
}
