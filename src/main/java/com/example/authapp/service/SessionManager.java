package com.example.authapp.service;

import com.example.authapp.exception.AuthException;
import com.example.authapp.model.UserSession;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

public class SessionManager {

    private final AtomicReference<UserSession> currentSession = new AtomicReference<>();

    public void setSession(UserSession session) {
        currentSession.set(session);
    }

    public Optional<UserSession> getSession() {
        UserSession session = currentSession.get();
        if (session == null || session.isExpired()) {
            return Optional.empty();
        }
        return Optional.of(session);
    }

    public void clearSession() {
        currentSession.set(null);
    }

    public boolean isAuthenticated() {
        return getSession().isPresent();
    }

    public boolean isAdmin() {
        return getSession().map(UserSession::isAdmin).orElse(false);
    }

    public UserSession requireAuthenticated() {
        return getSession()
                .orElseThrow(() -> new AuthException(401, "Сессия неактивна. Выполните вход."));
    }

    public UserSession requireAdmin() {
        UserSession session = requireAuthenticated();
        if (!session.isAdmin()) {
            throw new AuthException(403, "Доступ запрещён: требуются права ROLE_ADMIN.");
        }
        return session;
    }
}
