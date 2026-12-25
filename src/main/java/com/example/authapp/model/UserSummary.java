package com.example.authapp.model;

public record UserSummary(
        long id,
        String username,
        String email,
        Role role,
        String createdAt,
        int activeSessions
) {
}
