package com.dbms.security;

import com.dbms.model.User;
import com.dbms.storage.IStorageProvider;
import com.dbms.util.Security;
import java.util.*;

/**
 * Password recovery service for handling password reset processes.
 * Manages recovery sessions and security verification.
 * Author: Bryan Vela
 */
public class PasswordRecovery {

    private IStorageProvider storageProvider;
    private Authentication authentication;
    private Map<String, RecoverySession> activeRecoverySessions;
    private static final int TOKEN_EXPIRATION_MINUTES = 15;

    // CONSTRUCTOR

    /**
     * Constructor for PasswordRecovery 
     *
     * @param storageProvider the storage provider
     * @param authentication  the authentication service
     */
    public PasswordRecovery(IStorageProvider storageProvider, Authentication authentication) {
        this.storageProvider = storageProvider;
        this.authentication = authentication;
        this.activeRecoverySessions = new HashMap<>();
    }

    // RECOVERY PROCESS METHODS

    /**
     * Initiates the password recovery process for a user.
     *
     * @param userId the user ID
     * @return the recovery result
     */
    public RecoveryResult initiateRecovery(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            return RecoveryResult.USER_NOT_FOUND;
        }

        try {
            User user = authentication.loadUser(userId);
            if (user == null) {
                return RecoveryResult.USER_NOT_FOUND;
            }

            // Cancel any existing recovery session
            cancelRecovery(userId);

            // Create new recovery session
            String token = generateRecoveryToken(userId);
            RecoverySession session = new RecoverySession(userId, token);
            activeRecoverySessions.put(userId, session);

            return RecoveryResult.INITIATED;

        } catch (Exception e) {
            System.err.println("Error initiating recovery: " + e.getMessage());
            return RecoveryResult.SYSTEM_ERROR;
        }
    }

    /**
     * Validates the security answer for password recovery.
     *
     * @param userId the user ID
     * @param answer the security answer
     * @return the recovery result
     */
    public RecoveryResult validateSecurityAnswer(String userId, String answer) {
        if (userId == null || answer == null) {
            return RecoveryResult.SECURITY_ANSWER_INCORRECT;
        }

        try {
            User user = authentication.loadUser(userId);
            if (user == null) {
                return RecoveryResult.USER_NOT_FOUND;
            }

            RecoverySession session = activeRecoverySessions.get(userId);
            if (session == null || session.isExpired()) {
                return RecoveryResult.TOKEN_EXPIRED;
            }

            boolean isCorrect = user.verifySecurityAnswer(answer);
            if (isCorrect) {
                session.setAnswerVerified(true);
                return RecoveryResult.SECURITY_ANSWER_CORRECT;
            } else {
                return RecoveryResult.SECURITY_ANSWER_INCORRECT;
            }

        } catch (Exception e) {
            System.err.println("Error validating security answer: " + e.getMessage());
            return RecoveryResult.SYSTEM_ERROR;
        }
    }

    /**
     * Resets the password using a recovery token.
     *
     * @param token       the recovery token
     * @param newPassword the new password
     * @return the recovery result
     */
    public RecoveryResult resetPassword(String token, String newPassword) {
        if (token == null || newPassword == null) {
            return RecoveryResult.TOKEN_INVALID;
        }

        try {
            String userId = getUserIdFromToken(token);
            if (userId == null) {
                return RecoveryResult.TOKEN_INVALID;
            }

            RecoverySession session = activeRecoverySessions.get(userId);
            if (session == null || !session.getToken().equals(token)) {
                return RecoveryResult.TOKEN_INVALID;
            }

            if (session.isExpired()) {
                cancelRecovery(userId);
                return RecoveryResult.TOKEN_EXPIRED;
            }

            if (!session.isAnswerVerified()) {
                return RecoveryResult.SECURITY_ANSWER_INCORRECT;
            }

            // Validate new password
            if (!Security.isValidPassword(newPassword)) {
                return RecoveryResult.SYSTEM_ERROR;
            }

            User user = authentication.loadUser(userId);
            if (user == null) {
                return RecoveryResult.USER_NOT_FOUND;
            }

            // Update password
            user.updatePassword(newPassword);
            user.unlockAccount(); // Unlock account on successful password reset

            boolean saved = authentication.saveUser(user);
            if (saved) {
                cancelRecovery(userId);
                return RecoveryResult.PASSWORD_RESET_SUCCESS;
            } else {
                return RecoveryResult.SYSTEM_ERROR;
            }

        } catch (Exception e) {
            System.err.println("Error resetting password: " + e.getMessage());
            return RecoveryResult.SYSTEM_ERROR;
        }
    }

    /**
     * Cancels the recovery process for a user.
     *
     * @param userId the user ID
     * @return true if cancellation successful, false otherwise
     */
    public boolean cancelRecovery(String userId) {
        if (userId == null) {
            return false;
        }

        RecoverySession removed = activeRecoverySessions.remove(userId);
        return removed != null;
    }

    // TOKEN MANAGEMENT METHODS

    /**
     * Generates a recovery token for the specified user.
     *
     * @param userId the user ID
     * @return the recovery token
     */
    public String generateRecoveryToken(String userId) {
        String baseToken = Security.generateToken();
        return "RECOVERY_" + userId + "_" + baseToken;
    }

    /**
     * Validates if a token is valid and not expired.
     *
     * @param token the recovery token
     * @return true if token is valid, false otherwise
     */
    public boolean isValidToken(String token) {
        String userId = getUserIdFromToken(token);
        if (userId == null) {
            return false;
        }

        RecoverySession session = activeRecoverySessions.get(userId);
        return session != null &&
                session.getToken().equals(token) &&
                !session.isExpired();
    }

    /**
     * Extracts the user ID from a recovery token.
     *
     * @param token the recovery token
     * @return the user ID, or null if invalid token
     */
    public String getUserIdFromToken(String token) {
        if (token == null || !token.startsWith("RECOVERY_")) {
            return null;
        }

        try {
            String[] parts = token.split("_", 3);
            if (parts.length >= 3) {
                return parts[1];
            }
        } catch (Exception e) {
            System.err.println("Error extracting user ID from token: " + e.getMessage());
        }

        return null;
    }

    // RECOVERY SESSION MANAGEMENT METHODS

    /**
     * Cleans up expired recovery sessions.
     */
    public void cleanupExpiredSessions() {
        List<String> expiredUserIds = new ArrayList<>();

        for (Map.Entry<String, RecoverySession> entry : activeRecoverySessions.entrySet()) {
            if (entry.getValue().isExpired()) {
                expiredUserIds.add(entry.getKey());
            }
        }

        for (String userId : expiredUserIds) {
            activeRecoverySessions.remove(userId);
        }
    }

    /**
     * Checks if a user has an active recovery session.
     *
     * @param userId the user ID
     * @return true if user has active recovery session, false otherwise
     */
    public boolean hasActiveRecoverySession(String userId) {
        RecoverySession session = activeRecoverySessions.get(userId);
        return session != null && !session.isExpired();
    }

    // RESULTS AND DATA CLASSES

    /**
     * Enum representing possible recovery results.
     */
    public enum RecoveryResult {
        INITIATED,
        SECURITY_ANSWER_CORRECT,
        SECURITY_ANSWER_INCORRECT,
        PASSWORD_RESET_SUCCESS,
        TOKEN_EXPIRED,
        TOKEN_INVALID,
        USER_NOT_FOUND,
        SYSTEM_ERROR
    }

    /**
     * Inner class representing a recovery session.
     */
    public static class RecoverySession {
        private String userId;
        private String token;
        private Date initiatedTime;
        private boolean answerVerified;

        /**
         * Constructor for RecoverySession.
         *
         * @param userId the user ID
         * @param token  the recovery token
         */
        public RecoverySession(String userId, String token) {
            this.userId = userId;
            this.token = token;
            this.initiatedTime = new Date();
            this.answerVerified = false;
        }

        /**
         * Checks if the session has expired.
         *
         * @return true if expired, false otherwise
         */
        public boolean isExpired() {
            if (initiatedTime == null) {
                return true;
            }

            long currentTime = System.currentTimeMillis();
            long sessionAge = currentTime - initiatedTime.getTime();
            long expirationTime = TOKEN_EXPIRATION_MINUTES * 60 * 1000;

            return sessionAge > expirationTime;
        }

        // Getters and setters

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getToken() {
            return token;
        }

        public void setToken(String token) {
            this.token = token;
        }

        public Date getInitiatedTime() {
            return initiatedTime != null ? new Date(initiatedTime.getTime()) : null;
        }

        public void setInitiatedTime(Date initiatedTime) {
            this.initiatedTime = initiatedTime != null ? new Date(initiatedTime.getTime()) : null;
        }

        public boolean isAnswerVerified() {
            return answerVerified;
        }

        public void setAnswerVerified(boolean answerVerified) {
            this.answerVerified = answerVerified;
        }

        @Override
        public String toString() {
            return "RecoverySession{" +
                    "userId='" + userId + '\'' +
                    ", token='" + token + '\'' +
                    ", initiatedTime=" + initiatedTime +
                    ", answerVerified=" + answerVerified +
                    '}';
        }
    }
}