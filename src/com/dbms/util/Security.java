package com.dbms.util;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Centralized security utilities for cryptographic operations in the DBMS.
 * Provides password hashing, encryption, token generation, and input
 * validation.
 * Author: Bryan Vela
 */
public class Security {

    private static final String HASH_ALGORITHM = "SHA-256";
    private static final SecureRandom secureRandom = new SecureRandom();
    private static final int SALT_LENGTH = 16;

    // PASSWORD HASHING METHODS

    /**
     * Generates a cryptographically secure random salt.
     *
     * @return a Base64-encoded salt string
     */
    public static String generateSalt() {
        byte[] saltBytes = new byte[SALT_LENGTH];
        secureRandom.nextBytes(saltBytes);
        return Base64.getEncoder().encodeToString(saltBytes);
    }

    /**
     * Hashes a password with the provided salt using SHA-256.
     *
     * @param password the plain text password
     * @param salt     the salt to use for hashing
     * @return the Base64-encoded hashed password
     */
    public static String hashPassword(String password, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            digest.update(Base64.getDecoder().decode(salt));
            byte[] hashedBytes = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashedBytes);
        } catch (Exception e) {
            throw new RuntimeException("Error hashing password", e);
        }
    }

    /**
     * Verifies a password against a stored hash and salt.
     *
     * @param password       the plain text password to verify
     * @param salt           the salt used for the stored hash
     * @param hashedPassword the stored hashed password
     * @return true if the password matches, false otherwise
     */
    public static boolean verifyPassword(String password, String salt, String hashedPassword) {
        if (password == null || salt == null || hashedPassword == null) {
            return false;
        }
        String computedHash = hashPassword(password, salt);
        return computedHash.equals(hashedPassword);
    }

    // Encryption for security questions/answers

    /**
     * Encrypts plain text using AES encryption.
     *
     * @param plainText the text to encrypt
     * @param key       the encryption key (Base64-encoded)
     * @return the encrypted text (Base64-encoded)
     */
    public static String encrypt(String plainText, String key) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(key);
            SecretKeySpec secretKey = new SecretKeySpec(keyBytes, "AES");

            Cipher cipher = Cipher.getInstance("AES");
            cipher.init(Cipher.ENCRYPT_MODE, secretKey);

            byte[] encryptedBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(encryptedBytes);
        } catch (Exception e) {
            throw new RuntimeException("Error encrypting text", e);
        }
    }

    /**
     * Decrypts encrypted text using AES decryption.
     *
     * @param encryptedText the encrypted text (Base64-encoded)
     * @param key           the decryption key (Base64-encoded)
     * @return the decrypted plain text
     */
    public static String decrypt(String encryptedText, String key) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(key);
            SecretKeySpec secretKey = new SecretKeySpec(keyBytes, "AES");

            Cipher cipher = Cipher.getInstance("AES");
            cipher.init(Cipher.DECRYPT_MODE, secretKey);

            byte[] encryptedBytes = Base64.getDecoder().decode(encryptedText);
            byte[] decryptedBytes = cipher.doFinal(encryptedBytes);

            return new String(decryptedBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Error decrypting text", e);
        }
    }

    /**
     * Generates a new AES encryption key.
     *
     * @return a Base64-encoded encryption key
     */
    public static String generateEncryptionKey() {
        try {
            KeyGenerator keyGenerator = KeyGenerator.getInstance("AES");
            keyGenerator.init(256);
            SecretKey secretKey = keyGenerator.generateKey();
            return Base64.getEncoder().encodeToString(secretKey.getEncoded());
        } catch (Exception e) {
            throw new RuntimeException("Error generating encryption key", e);
        }
    }

    // TOKEN GENERATION AND PASSWORD METHODS

    /**
     * Generates a secure random token with timestamp for password recovery.
     *
     * @return a token string containing random data and timestamp
     */
    public static String generateToken() {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        long timestamp = System.currentTimeMillis();
        String randomPart = Base64.getEncoder().encodeToString(randomBytes);
        return randomPart + ":" + timestamp;
    }

    /**
     * Checks if a token has expired based on the provided expiration time.
     *
     * @param token             the token to check
     * @param expirationMinutes the expiration time in minutes
     * @return true if the token is expired, false otherwise
     */
    public static boolean isTokenExpired(String token, long expirationMinutes) {
        try {
            String timestamp = extractTimestampFromToken(token);
            if (timestamp == null) {
                return true;
            }

            long tokenTime = Long.parseLong(timestamp);
            long currentTime = System.currentTimeMillis();
            long expirationTime = expirationMinutes * 60 * 1000;

            return (currentTime - tokenTime) > expirationTime;
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Extracts the timestamp from a token.
     *
     * @param token the token containing timestamp
     * @return the timestamp as string, or null if extraction fails
     */
    public static String extractTimestampFromToken(String token) {
        if (token == null) {
            return null;
        }

        try {
            String[] parts = token.split(":");
            if (parts.length >= 2) {
                return parts[parts.length - 1];
            }
        } catch (Exception e) {
            // Return null on error
        }

        return null;
    }

    // INPUT VALIDATION METHODS

    /**
     * Validates a user ID according to security policies.
     *
     * @param userId the user ID to validate
     * @return true if the user ID is valid, false otherwise
     */
    public static boolean isValidUserId(String userId) {
        if (userId == null) {
            return false;
        }

        String trimmed = userId.trim();

        // Length check (3-50 characters)
        if (trimmed.length() < 3 || trimmed.length() > 50) {
            return false;
        }

        // Pattern check: alphanumeric, underscore, dot, hyphen
        return trimmed.matches("^[a-zA-Z0-9_][a-zA-Z0-9_.-]*$");
    }

    /**
     * Validates a password according to security policies.
     *
     * @param password the password to validate
     * @return true if the password meets security requirements, false otherwise
     */
    public static boolean isValidPassword(String password) {
        if (password == null) {
            return false;
        }

        // Length check (8-128 characters)
        if (password.length() < 8 || password.length() > 128) {
            return false;
        }

        // Must contain at least one uppercase letter
        if (!password.matches(".*[A-Z].*")) {
            return false;
        }

        // Must contain at least one lowercase letter
        if (!password.matches(".*[a-z].*")) {
            return false;
        }

        // Must contain at least one digit
        if (!password.matches(".*[0-9].*")) {
            return false;
        }

        // Must contain at least one special character
        if (!password.matches(".*[!@#$%^&*(),.?\":{}|<>].*")) {
            return false;
        }

        return true;
    }

    /**
     * Checks if input contains special characters.
     *
     * @param input the input string to check
     * @return true if the input contains special characters, false otherwise
     */
    public static boolean containsSpecialChars(String input) {
        if (input == null) {
            return false;
        }

        return input.matches(".*[!@#$%^&*(),.?\":{}|<>].*");
    }

    // HELPER METHODS

    /**
     * Converts byte array to hexadecimal string.
     *
     * @param bytes the byte array to convert
     * @return the hexadecimal string representation
     */
    private static String bytesToHex(byte[] bytes) {
        if (bytes == null) {
            return null;
        }

        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }

    /**
     * Converts hexadecimal string to byte array.
     *
     * @param hex the hexadecimal string to convert
     * @return the byte array representation
     */
    private static byte[] hexToBytes(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            return null;
        }

        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < hex.length(); i += 2) {
            bytes[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4) +
                    Character.digit(hex.charAt(i + 1), 16));
        }
        return bytes;
    }
}