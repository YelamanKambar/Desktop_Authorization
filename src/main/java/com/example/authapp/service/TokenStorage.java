package com.example.authapp.service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

/**
 * Безопасное локальное хранилище токена сессии:
 * токен шифруется алгоритмом AES-256-GCM с ключом, выведенным через PBKDF2WithHmacSHA256,
 * и сохраняется в системных Preferences пользователя.
 */
public class TokenStorage {

    private static final Logger LOGGER = Logger.getLogger(TokenStorage.class.getName());
    private static final String PREF_TOKEN_KEY = "enc_session_token";
    private static final String PREF_SALT_KEY = "kdf_salt";
    private static final String APP_PEPPER = "fx-auth-desktop::v1::local-session-cipher";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int PBKDF2_ITERATIONS = 65_536;
    private static final int KEY_LENGTH_BITS = 256;

    private final Preferences preferences;
    private final SecureRandom secureRandom = new SecureRandom();

    public TokenStorage() {
        this.preferences = Preferences.userNodeForPackage(TokenStorage.class);
    }

    public synchronized void saveToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            clearToken();
            return;
        }
        try {
            SecretKey key = deriveKey();
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(rawToken.getBytes(StandardCharsets.UTF_8));

            String encoded = Base64.getEncoder().encodeToString(iv)
                    + ":" + Base64.getEncoder().encodeToString(ciphertext);
            preferences.put(PREF_TOKEN_KEY, encoded);
            preferences.flush();
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Не удалось зашифровать и сохранить токен сессии", e);
            throw new IllegalStateException("Ошибка сохранения токена сессии.", e);
        }
    }

    public synchronized Optional<String> loadToken() {
        String encoded = preferences.get(PREF_TOKEN_KEY, null);
        if (encoded == null || encoded.isBlank()) {
            return Optional.empty();
        }
        String[] parts = encoded.split(":", 2);
        if (parts.length != 2) {
            clearToken();
            return Optional.empty();
        }
        try {
            byte[] iv = Base64.getDecoder().decode(parts[0]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[1]);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(ciphertext);
            return Optional.of(new String(plainBytes, StandardCharsets.UTF_8));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            LOGGER.log(Level.WARNING, "Сохранённый токен повреждён или не прошёл проверку подлинности; очистка.");
            clearToken();
            return Optional.empty();
        }
    }

    public synchronized void clearToken() {
        preferences.remove(PREF_TOKEN_KEY);
        try {
            preferences.flush();
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Ошибка сброса Preferences", e);
        }
    }

    private SecretKey deriveKey() throws GeneralSecurityException {
        byte[] salt = getOrCreateSalt();
        String machineBinding = String.join("|",
                APP_PEPPER,
                System.getProperty("user.name", "default"),
                System.getProperty("user.home", ""),
                System.getProperty("os.name", "")
        );
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(machineBinding.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
        byte[] secretBytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(secretBytes, "AES");
    }

    private byte[] getOrCreateSalt() {
        String existing = preferences.get(PREF_SALT_KEY, null);
        if (existing != null && !existing.isBlank()) {
            try {
                return Base64.getDecoder().decode(existing);
            } catch (IllegalArgumentException ignored) {
                // Перегенерируем повреждённую соль
            }
        }
        byte[] salt = new byte[16];
        secureRandom.nextBytes(salt);
        preferences.put(PREF_SALT_KEY, Base64.getEncoder().encodeToString(salt));
        return salt;
    }
}
