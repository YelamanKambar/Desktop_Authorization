package com.example.authapp.model;

public enum Role {
    USER("ROLE_USER", "Пользователь"),
    ADMIN("ROLE_ADMIN", "Администратор");

    private final String authority;
    private final String displayName;

    Role(String authority, String displayName) {
        this.authority = authority;
        this.displayName = displayName;
    }

    public String getAuthority() {
        return authority;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isAdmin() {
        return this == ADMIN;
    }

    public static Role fromString(String value) {
        if (value == null) {
            return USER;
        }
        String normalized = value.trim().toUpperCase();
        if ("ADMIN".equals(normalized) || "ROLE_ADMIN".equals(normalized)) {
            return ADMIN;
        }
        return USER;
    }
}
