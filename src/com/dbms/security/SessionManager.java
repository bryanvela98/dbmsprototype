package com.dbms.security;

import java.util.*;

/**
 * Session manager for handling user sessions in the DBMS.
 * Implements singleton pattern for centralized session management.
 * Author: Bryan Vela
 */

public class SessionManager {

    private static SessionManager instance;
    private Map<String, UserSession> activeSessions;
    private Map<String, Long> sessionTimestamps;
    private static final long SESSION_TIMEOUT_MINUTES = 10;

    // Singleton pattern

    /**
     * Gets the singleton instance of SessionManager.
     *
     * @return the SessionManager instance
     */
    public static SessionManager getInstance() {
        if (instance == null) {
            instance = new SessionManager();
        }
        return instance;
    }

    /**
     * Private constructor for singleton pattern.
     */
    private SessionManager() {
        this.activeSessions = new HashMap<>();
        this.sessionTimestamps = new HashMap<>();
    }

    // SESSION MANAGEMENT METHODS

    /**
     * Creates a new session for the specified user.
     *
     * @param userId the user ID
     * @return the session ID
     */
    public String createSession(String userId) {
        String sessionId = generateSessionId();
        UserSession session = new UserSession(userId, sessionId);

        activeSessions.put(sessionId, session);
        sessionTimestamps.put(sessionId, System.currentTimeMillis());

        return sessionId;
    }

    /**
     * Checks if a session is valid and not expired.
     *
     * @param sessionId the session ID to validate
     * @return true if session is valid, false otherwise
     */
    public boolean isValidSession(String sessionId) {
        if (sessionId == null || !activeSessions.containsKey(sessionId)) {
            return false;
        }

        if (isSessionExpired(sessionId)) {
            invalidateSession(sessionId);
            return false;
        }

        return true;
    }

    /**
     * Gets the current user for the specified session.
     *
     * @param sessionId the session ID
     * @return the user ID, or null if session is invalid
     */
    public String getCurrentUser(String sessionId) {
        if (!isValidSession(sessionId)) {
            return null;
        }

        UserSession session = activeSessions.get(sessionId);
        return session != null ? session.getUserId() : null;
    }

    /**
     * Invalidates the specified session.
     *
     * @param sessionId the session ID to invalidate
     */
    public void invalidateSession(String sessionId) {
        activeSessions.remove(sessionId);
        sessionTimestamps.remove(sessionId);
    }

    /**
     * Removes all expired sessions.
     */
    public void cleanupExpiredSessions() {
        List<String> expiredSessions = new ArrayList<>();

        for (String sessionId : activeSessions.keySet()) {
            if (isSessionExpired(sessionId)) {
                expiredSessions.add(sessionId);
            }
        }

        for (String sessionId : expiredSessions) {
            invalidateSession(sessionId);
        }
    }

    // SESSION VALIDATION METHODS

    /**
     * Checks if a session has expired.
     *
     * @param sessionId the session ID to check
     * @return true if session is expired, false otherwise
     */
    public boolean isSessionExpired(String sessionId) {
        Long timestamp = sessionTimestamps.get(sessionId);
        if (timestamp == null) {
            return true;
        }

        long currentTime = System.currentTimeMillis();
        long sessionAge = currentTime - timestamp;
        long timeoutMillis = SESSION_TIMEOUT_MINUTES * 60 * 1000;

        return sessionAge > timeoutMillis;
    }

    /**
     * Refreshes the session timestamp to extend its validity.
     *
     * @param sessionId the session ID to refresh
     */
    public void refreshSession(String sessionId) {
        if (activeSessions.containsKey(sessionId)) {
            sessionTimestamps.put(sessionId, System.currentTimeMillis());

            UserSession session = activeSessions.get(sessionId);
            if (session != null) {
                session.setLastActivity(new Date());
            }
        }
    }

    /**
     * Gets a list of all active session IDs.
     *
     * @return list of active session IDs
     */
    public List<String> getActiveSessions() {
        cleanupExpiredSessions();
        return new ArrayList<>(activeSessions.keySet());
    }

    // HELPER METHODS

    /**
     * Generates a unique session ID.
     *
     * @return a unique session ID
     */
    private String generateSessionId() {
        return "SESSION_" + System.currentTimeMillis() + "_" + Math.random();
    }

    // Inner class for session data

    /**
     * Inner class representing a user session.
     */
    public static class UserSession {
        private String userId;
        private String sessionId;
        private Date loginTime;
        private Date lastActivity;

        /**
         * Constructor for UserSession.
         *
         * @param userId    the user ID
         * @param sessionId the session ID
         */
        public UserSession(String userId, String sessionId) {
            this.userId = userId;
            this.sessionId = sessionId;
            this.loginTime = new Date();
            this.lastActivity = new Date();
        }

        // Getters and setters

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getSessionId() {
            return sessionId;
        }

        public void setSessionId(String sessionId) {
            this.sessionId = sessionId;
        }

        public Date getLoginTime() {
            return loginTime != null ? new Date(loginTime.getTime()) : null;
        }

        public void setLoginTime(Date loginTime) {
            this.loginTime = loginTime != null ? new Date(loginTime.getTime()) : null;
        }

        public Date getLastActivity() {
            return lastActivity != null ? new Date(lastActivity.getTime()) : null;
        }

        public void setLastActivity(Date lastActivity) {
            this.lastActivity = lastActivity != null ? new Date(lastActivity.getTime()) : null;
        }

        @Override
        public String toString() {
            return "UserSession{" +
                    "userId='" + userId + '\'' +
                    ", sessionId='" + sessionId + '\'' +
                    ", loginTime=" + loginTime +
                    ", lastActivity=" + lastActivity +
                    '}';
        }
    }
}