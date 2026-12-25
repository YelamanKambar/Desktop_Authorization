package com.example.authapp.model;

import java.time.Instant;

public record UserSession(
        long userId,
        String username,
        String email,
        Role role,
        String token,
        Instant expiresAt
) {
    public boolean isExpired() {
        return expiresAt == null || Instant.now().isAfter(expiresAt);
    }

    public boolean isAdmin() {
        return role != null && role.isAdmin();
    }
}
