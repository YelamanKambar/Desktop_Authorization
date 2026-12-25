package com.example.authapp.service;

import com.example.authapp.exception.AuthException;
import com.example.authapp.model.AuthResult;
import com.example.authapp.model.Role;
import com.example.authapp.model.UserSession;
import com.example.authapp.model.UserSummary;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

public class SqliteAuthClient implements AuthClient {

    private static final int BCRYPT_ROUNDS = 12;
    private static final Duration SHORT_SESSION_TTL = Duration.ofHours(8);
    private static final Duration REMEMBER_ME_TTL = Duration.ofDays(14);
    private static final DateTimeFormatter ISO_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final Path dbPath;
    private final SecureRandom secureRandom = new SecureRandom();

    public SqliteAuthClient() {
        this(Path.of(System.getProperty("user.home"), ".fx-auth-desktop", "auth.db"));
    }

    public SqliteAuthClient(Path dbPath) {
        this.dbPath = dbPath;
    }

    @Override
    public void initialize() {
        try {
            Files.createDirectories(dbPath.getParent());
            try (Connection conn = openConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("""
                        CREATE TABLE IF NOT EXISTS users (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                            email TEXT NOT NULL UNIQUE COLLATE NOCASE,
                            password_hash TEXT NOT NULL,
                            role TEXT NOT NULL,
                            created_at TEXT NOT NULL
                        )
                        """);

                stmt.execute("""
                        CREATE TABLE IF NOT EXISTS sessions (
                            token_hash TEXT PRIMARY KEY,
                            user_id INTEGER NOT NULL,
                            expires_at INTEGER NOT NULL,
                            revoked INTEGER NOT NULL DEFAULT 0,
                            FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
                        )
                        """);

                seedDefaultUser(conn, "admin", "admin@example.com", "Admin123!", Role.ADMIN);
                seedDefaultUser(conn, "user", "user@example.com", "User123!", Role.USER);
            }
        } catch (Exception e) {
            throw new AuthException(500, "Не удалось инициализировать локальную базу данных.", e);
        }
    }

    private void seedDefaultUser(Connection conn,
                                 String username,
                                 String email,
                                 String rawPassword,
                                 Role role) throws SQLException {
        String checkSql = "SELECT 1 FROM users WHERE email = ? OR username = ?";
        try (PreparedStatement check = conn.prepareStatement(checkSql)) {
            check.setString(1, email);
            check.setString(2, username);
            try (ResultSet rs = check.executeQuery()) {
                if (rs.next()) {
                    return;
                }
            }
        }

        String insertSql = """
                INSERT INTO users (username, email, password_hash, role, created_at)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
            insert.setString(1, username);
            insert.setString(2, email);
            insert.setString(3, BCrypt.hashpw(rawPassword, BCrypt.gensalt(BCRYPT_ROUNDS)));
            insert.setString(4, role.name());
            insert.setString(5, ISO_FORMATTER.format(Instant.now()));
            insert.executeUpdate();
        }
    }

    @Override
    public AuthResult login(String identifier, String password, boolean rememberMe) {
        String sql = """
                SELECT id, username, email, password_hash, role
                FROM users
                WHERE email = ? OR username = ?
                """;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, identifier.trim());
            ps.setString(2, identifier.trim());

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new AuthException(401, "Неверный email/имя пользователя или пароль.");
                }

                String storedHash = rs.getString("password_hash");
                if (!BCrypt.checkpw(password, storedHash)) {
                    throw new AuthException(401, "Неверный email/имя пользователя или пароль.");
                }

                long userId = rs.getLong("id");
                String username = rs.getString("username");
                String email = rs.getString("email");
                Role role = Role.fromString(rs.getString("role"));

                String rawToken = generateSecureToken();
                Instant expiresAt = Instant.now().plus(rememberMe ? REMEMBER_ME_TTL : SHORT_SESSION_TTL);

                insertSession(conn, rawToken, userId, expiresAt);

                UserSession session = new UserSession(userId, username, email, role, rawToken, expiresAt);
                return AuthResult.success(session, "Вход выполнен успешно.");
            }
        } catch (AuthException e) {
            throw e;
        } catch (SQLException e) {
            throw new AuthException(500, "Ошибка обращения к базе данных при входе.", e);
        }
    }

    @Override
    public AuthResult register(String username, String email, String password) {
        String normalizedUsername = username.trim();
        String normalizedEmail = email.trim().toLowerCase();

        try (Connection conn = openConnection()) {
            String duplicateSql = "SELECT username, email FROM users WHERE email = ? OR username = ?";
            try (PreparedStatement check = conn.prepareStatement(duplicateSql)) {
                check.setString(1, normalizedEmail);
                check.setString(2, normalizedUsername);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next()) {
                        if (normalizedEmail.equalsIgnoreCase(rs.getString("email"))) {
                            throw new AuthException(409, "Пользователь с таким email уже зарегистрирован.");
                        }
                        throw new AuthException(409, "Имя пользователя уже занято.");
                    }
                }
            }

            String passwordHash = BCrypt.hashpw(password, BCrypt.gensalt(BCRYPT_ROUNDS));
            String insertSql = """
                    INSERT INTO users (username, email, password_hash, role, created_at)
                    VALUES (?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
                insert.setString(1, normalizedUsername);
                insert.setString(2, normalizedEmail);
                insert.setString(3, passwordHash);
                insert.setString(4, Role.USER.name());
                insert.setString(5, ISO_FORMATTER.format(Instant.now()));
                insert.executeUpdate();
            }

            return AuthResult.created("Аккаунт успешно создан. Войдите, используя свои учётные данные.");
        } catch (AuthException e) {
            throw e;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                throw new AuthException(409, "Пользователь с таким email или именем уже существует.", e);
            }
            throw new AuthException(500, "Ошибка базы данных при регистрации.", e);
        }
    }

    @Override
    public AuthResult restoreSession(String token) {
        if (token == null || token.isBlank()) {
            throw new AuthException(401, "Токен сессии отсутствует.");
        }

        try (Connection conn = openConnection()) {
            UserSession session = loadActiveSession(conn, token);
            return AuthResult.success(session, "Сессия восстановлена.");
        } catch (AuthException e) {
            throw e;
        } catch (SQLException e) {
            throw new AuthException(500, "Ошибка проверки сессии.", e);
        }
    }

    @Override
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        String sql = "UPDATE sessions SET revoked = 1 WHERE token_hash = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sha256Hex(token));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new AuthException(500, "Не удалось отозвать сессию на стороне хранилища.", e);
        }
    }

    @Override
    public List<UserSummary> findAllUsers(UserSession requester) {
        try (Connection conn = openConnection()) {
            UserSession verified = verifyAdminSession(conn, requester);
            if (!verified.isAdmin()) {
                throw new AuthException(403, "Доступ запрещён: требуются права ROLE_ADMIN.");
            }

            String sql = """
                    SELECT u.id, u.username, u.email, u.role, u.created_at,
                           COUNT(CASE WHEN s.revoked = 0 AND s.expires_at > ? THEN 1 END) AS active_sessions
                    FROM users u
                    LEFT JOIN sessions s ON s.user_id = u.id
                    GROUP BY u.id, u.username, u.email, u.role, u.created_at
                    ORDER BY u.id ASC
                    """;

            List<UserSummary> users = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, Instant.now().toEpochMilli());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        users.add(new UserSummary(
                                rs.getLong("id"),
                                rs.getString("username"),
                                rs.getString("email"),
                                Role.fromString(rs.getString("role")),
                                rs.getString("created_at"),
                                rs.getInt("active_sessions")
                        ));
                    }
                }
            }
            return users;
        } catch (AuthException e) {
            throw e;
        } catch (SQLException e) {
            throw new AuthException(500, "Не удалось загрузить список пользователей.", e);
        }
    }

    @Override
    public void revokeUserSessions(UserSession requester, long targetUserId) {
        try (Connection conn = openConnection()) {
            verifyAdminSession(conn, requester);

            String sql = "UPDATE sessions SET revoked = 1 WHERE user_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, targetUserId);
                ps.executeUpdate();
            }
        } catch (AuthException e) {
            throw e;
        } catch (SQLException e) {
            throw new AuthException(500, "Не удалось отозвать сессии пользователя.", e);
        }
    }

    private UserSession verifyAdminSession(Connection conn, UserSession requester) throws SQLException {
        if (requester == null || requester.token() == null) {
            throw new AuthException(401, "Требуется авторизация.");
        }
        UserSession active = loadActiveSession(conn, requester.token());
        if (!active.isAdmin()) {
            throw new AuthException(403, "Доступ запрещён: требуются права ROLE_ADMIN.");
        }
        return active;
    }

    private UserSession loadActiveSession(Connection conn, String rawToken) throws SQLException {
        String sql = """
                SELECT s.expires_at, s.revoked, u.id, u.username, u.email, u.role
                FROM sessions s
                JOIN users u ON u.id = s.user_id
                WHERE s.token_hash = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sha256Hex(rawToken));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new AuthException(401, "Сессия не найдена или недействительна.");
                }

                boolean revoked = rs.getInt("revoked") == 1;
                Instant expiresAt = Instant.ofEpochMilli(rs.getLong("expires_at"));
                if (revoked || Instant.now().isAfter(expiresAt)) {
                    throw new AuthException(401, "Срок действия сессии истёк. Выполните вход повторно.");
                }

                return new UserSession(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("email"),
                        Role.fromString(rs.getString("role")),
                        rawToken,
                        expiresAt
                );
            }
        }
    }

    private void insertSession(Connection conn, String rawToken, long userId, Instant expiresAt) throws SQLException {
        String sql = "INSERT INTO sessions (token_hash, user_id, expires_at, revoked) VALUES (?, ?, ?, 0)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sha256Hex(rawToken));
            ps.setLong(2, userId);
            ps.setLong(3, expiresAt.toEpochMilli());
            ps.executeUpdate();
        }
    }

    private Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
        }
        return connection;
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 недоступен в текущей JVM", e);
        }
    }
}
