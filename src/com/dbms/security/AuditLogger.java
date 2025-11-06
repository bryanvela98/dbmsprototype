package com.dbms.security;

import com.dbms.storage.IStorageProvider;
import java.util.*;
import java.text.SimpleDateFormat;

/**
 * Audit logger for tracking security events and user activities in the DBMS.
 * Provides comprehensive logging and retrieval capabilities for security
 * monitoring.
 * Author: Bryan Vela
 */
public class AuditLogger {

    private IStorageProvider storageProvider;
    private String logFilePath;
    private static final String LOG_FORMAT = "JSON"; // or CSV

    /**
     * Constructor for AuditLogger
     *
     * @param storageProvider the storage provider for persisting logs
     */
    public AuditLogger(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.logFilePath = "audit_logs";
    }

    // LOGGING METHODS

    /**
     * Logs a login attempt.
     *
     * @param userId     the user ID
     * @param successful whether the login was successful
     * @param ipAddress  the IP address of the attempt
     */
    public void logLoginAttempt(String userId, boolean successful, String ipAddress) {
        SecurityEventType eventType = successful ? SecurityEventType.LOGIN_SUCCESS : SecurityEventType.LOGIN_FAILED;
        String details = "Login attempt from IP: " + ipAddress;

        AuditLogEntry entry = new AuditLogEntry(userId, eventType, successful, ipAddress, details);
        saveLogEntry(entry);
    }

    /**
     * Logs a password reset event.
     *
     * @param userId     the user ID
     * @param successful whether the reset was successful
     */
    public void logPasswordReset(String userId, boolean successful) {
        String details = successful ? "Password reset completed" : "Password reset failed";

        AuditLogEntry entry = new AuditLogEntry(userId, SecurityEventType.PASSWORD_RESET, successful, null, details);
        saveLogEntry(entry);
    }

    /**
     * Logs an account lockout event.
     *
     * @param userId the user ID that was locked
     */
    public void logAccountLockout(String userId) {
        String details = "Account locked due to failed login attempts";

        AuditLogEntry entry = new AuditLogEntry(userId, SecurityEventType.ACCOUNT_LOCKED, true, null, details);
        saveLogEntry(entry);
    }

    /**
     * Logs a general security event.
     *
     * @param userId    the user ID
     * @param eventType the type of security event
     * @param details   additional details about the event
     */
    public void logSecurityEvent(String userId, SecurityEventType eventType, String details) {
        AuditLogEntry entry = new AuditLogEntry(userId, eventType, true, null, details);
        saveLogEntry(entry);
    }

    /**
     * Logs a query execution event.
     *
     * @param userId     the user ID
     * @param query      the executed query
     * @param successful whether the query executed successfully
     */
    public void logQueryExecution(String userId, String query, boolean successful) {
        String details = "Query: " + (query.length() > 100 ? query.substring(0, 100) + "..." : query);

        AuditLogEntry entry = new AuditLogEntry(userId, SecurityEventType.QUERY_EXECUTED, successful, null, details);
        saveLogEntry(entry);
    }

    // LOG RETRIEVAL (FOR ADMIN FEATURES)

    /**
     * Gets login attempts for a specific user within a date range.
     *
     * @param userId   the user ID
     * @param fromDate the start date
     * @param toDate   the end date
     * @return list of matching audit log entries
     */
    public List<AuditLogEntry> getLoginAttempts(String userId, Date fromDate, Date toDate) {
        List<AuditLogEntry> allLogs = loadAllLogs();
        List<AuditLogEntry> result = new ArrayList<>();

        for (AuditLogEntry entry : allLogs) {
            if (entry.getUserId().equals(userId) &&
                    (entry.getEventType() == SecurityEventType.LOGIN_SUCCESS ||
                            entry.getEventType() == SecurityEventType.LOGIN_FAILED)
                    &&
                    isWithinDateRange(entry.getTimestamp(), fromDate, toDate)) {
                result.add(entry);
            }
        }

        return result;
    }

    /**
     * Gets all security events within a date range.
     *
     * @param fromDate the start date
     * @param toDate   the end date
     * @return list of matching audit log entries
     */
    public List<AuditLogEntry> getAllSecurityEvents(Date fromDate, Date toDate) {
        List<AuditLogEntry> allLogs = loadAllLogs();
        List<AuditLogEntry> result = new ArrayList<>();

        for (AuditLogEntry entry : allLogs) {
            if (isWithinDateRange(entry.getTimestamp(), fromDate, toDate)) {
                result.add(entry);
            }
        }

        return result;
    }

    /**
     * Gets failed login attempts within a date range.
     *
     * @param fromDate the start date
     * @param toDate   the end date
     * @return list of failed login attempts
     */
    public List<AuditLogEntry> getFailedLoginAttempts(Date fromDate, Date toDate) {
        List<AuditLogEntry> allLogs = loadAllLogs();
        List<AuditLogEntry> result = new ArrayList<>();

        for (AuditLogEntry entry : allLogs) {
            if (entry.getEventType() == SecurityEventType.LOGIN_FAILED &&
                    isWithinDateRange(entry.getTimestamp(), fromDate, toDate)) {
                result.add(entry);
            }
        }

        return result;
    }

    /**
     * Gets the last successful login for a user.
     *
     * @param userId the user ID
     * @return the last successful login entry, or null if none found
     */
    public AuditLogEntry getLastSuccessfulLogin(String userId) {
        List<AuditLogEntry> allLogs = loadAllLogs();
        AuditLogEntry lastLogin = null;

        for (AuditLogEntry entry : allLogs) {
            if (entry.getUserId().equals(userId) &&
                    entry.getEventType() == SecurityEventType.LOGIN_SUCCESS &&
                    entry.isSuccessful()) {
                if (lastLogin == null || entry.getTimestamp().after(lastLogin.getTimestamp())) {
                    lastLogin = entry;
                }
            }
        }

        return lastLogin;
    }

    // ADMIN QUERY SUPPORT

    /**
     * Executes a SQL-like query on the audit logs.
     *
     * @param sqlLikeQuery the query string
     * @return list of matching audit log entries
     */
    public List<AuditLogEntry> executeLogQuery(String sqlLikeQuery) {
        // Simple implementation - in a real system this would be more sophisticated
        List<AuditLogEntry> allLogs = loadAllLogs();
        List<AuditLogEntry> result = new ArrayList<>();

        String query = sqlLikeQuery.toLowerCase();

        for (AuditLogEntry entry : allLogs) {
            if (matchesQuery(entry, query)) {
                result.add(entry);
            }
        }

        return result;
    }

    // MAINTENANCE

    /**
     * Archives old logs older than the specified number of days.
     *
     * @param daysToKeep the number of days to keep logs
     * @return true if archiving was successful, false otherwise
     */
    public boolean archiveOldLogs(int daysToKeep) {
        try {
            List<AuditLogEntry> allLogs = loadAllLogs();
            List<AuditLogEntry> logsToKeep = new ArrayList<>();

            Date cutoffDate = new Date(System.currentTimeMillis() - (daysToKeep * 24 * 60 * 60 * 1000L));

            for (AuditLogEntry entry : allLogs) {
                if (entry.getTimestamp().after(cutoffDate)) {
                    logsToKeep.add(entry);
                }
            }

            // Save only the logs to keep
            return saveAllLogs(logsToKeep);

        } catch (Exception e) {
            System.err.println("Error archiving old logs: " + e.getMessage());
            return false;
        }
    }

    /**
     * Gets the total size of log files.
     *
     * @return the size in bytes
     */
    public long getLogFileSize() {
        return storageProvider.getSize(logFilePath);
    }

    // PRIVATE HELPER METHODS

    /**
     * Saves a log entry to storage.
     *
     * @param entry the log entry to save
     */
    private void saveLogEntry(AuditLogEntry entry) {
        try {
            String key = generateLogKey(entry);

            // Use the LOG_FORMAT constant to determine how to store the entry
            Object dataToSave;
            if (LOG_FORMAT.equals("JSON")) {
                dataToSave = entry.toJSON();
            } else if (LOG_FORMAT.equals("CSV")) {
                dataToSave = entry.toCSV();
            } else {
                dataToSave = entry; // Default to object serialization
            }

            storageProvider.save(key, dataToSave);
        } catch (Exception e) {
            System.err.println("Error saving log entry: " + e.getMessage());
        }
    }

    /**
     * Loads all log entries from storage.
     *
     * @return list of all log entries
     */
    private List<AuditLogEntry> loadAllLogs() {
        try {
            return storageProvider.loadAll("audit_*", AuditLogEntry.class);
        } catch (Exception e) {
            System.err.println("Error loading logs: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * Saves all log entries to storage.
     *
     * @param logs the log entries to save
     * @return true if successful, false otherwise
     */
    private boolean saveAllLogs(List<AuditLogEntry> logs) {
        try {
            Map<String, Object> dataMap = new HashMap<>();
            for (AuditLogEntry entry : logs) {
                String key = generateLogKey(entry);
                dataMap.put(key, entry);
            }
            return storageProvider.saveAll(dataMap);
        } catch (Exception e) {
            System.err.println("Error saving all logs: " + e.getMessage());
            return false;
        }
    }

    /**
     * Generates a unique key for a log entry.
     *
     * @param entry the log entry
     * @return the unique key
     */
    private String generateLogKey(AuditLogEntry entry) {
        return "audit_" + entry.getTimestamp().getTime() + "_" + Math.random();
    }

    /**
     * Checks if a timestamp is within a date range.
     *
     * @param timestamp the timestamp to check
     * @param fromDate  the start date
     * @param toDate    the end date
     * @return true if within range, false otherwise
     */
    private boolean isWithinDateRange(Date timestamp, Date fromDate, Date toDate) {
        return (fromDate == null || timestamp.after(fromDate) || timestamp.equals(fromDate)) &&
                (toDate == null || timestamp.before(toDate) || timestamp.equals(toDate));
    }

    /**
     * Checks if a log entry matches a simple query.
     *
     * @param entry the log entry
     * @param query the query string
     * @return true if matches, false otherwise
     */
    private boolean matchesQuery(AuditLogEntry entry, String query) {
        String entryText = (entry.getUserId() + " " + entry.getEventType() + " " + entry.getDetails()).toLowerCase();
        return entryText.contains(query);
    }

    // ENUMS AND DATA CLASSES

    /**
     * Enum representing types of security events.
     */
    public enum SecurityEventType {
        LOGIN_SUCCESS,
        LOGIN_FAILED,
        PASSWORD_RESET,
        ACCOUNT_LOCKED,
        ACCOUNT_UNLOCKED,
        QUERY_EXECUTED,
        UNAUTHORIZED_ACCESS
    }

    /**
     * Class representing an audit log entry.
     */
    public static class AuditLogEntry {
        private Date timestamp;
        private String userId;
        private SecurityEventType eventType;
        private boolean successful;
        private String ipAddress;
        private String details;

        /**
         * Constructor for AuditLogEntry.
         *
         * @param userId     the user ID
         * @param eventType  the event type
         * @param successful whether the event was successful
         * @param ipAddress  the IP address (can be null)
         * @param details    additional details
         */
        public AuditLogEntry(String userId, SecurityEventType eventType, boolean successful, String ipAddress,
                String details) {
            this.timestamp = new Date();
            this.userId = userId;
            this.eventType = eventType;
            this.successful = successful;
            this.ipAddress = ipAddress;
            this.details = details;
        }

        /**
         * Default constructor.
         */
        public AuditLogEntry() {
            this.timestamp = new Date();
        }

        /**
         * Converts the entry to JSON format.
         *
         * @return JSON string representation
         */
        public String toJSON() {
            StringBuilder json = new StringBuilder();
            json.append("{");
            json.append("\"timestamp\":\"").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(timestamp))
                    .append("\",");
            json.append("\"userId\":\"").append(userId != null ? userId : "").append("\",");
            json.append("\"eventType\":\"").append(eventType != null ? eventType.toString() : "").append("\",");
            json.append("\"successful\":").append(successful).append(",");
            json.append("\"ipAddress\":\"").append(ipAddress != null ? ipAddress : "").append("\",");
            json.append("\"details\":\"").append(details != null ? details.replace("\"", "\\\"") : "").append("\"");
            json.append("}");
            return json.toString();
        }

        /**
         * Converts the entry to CSV format.
         *
         * @return CSV string representation
         */
        public String toCSV() {
            StringBuilder csv = new StringBuilder();
            csv.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(timestamp)).append(",");
            csv.append(userId != null ? userId : "").append(",");
            csv.append(eventType != null ? eventType.toString() : "").append(",");
            csv.append(successful).append(",");
            csv.append(ipAddress != null ? ipAddress : "").append(",");
            csv.append("\"").append(details != null ? details.replace("\"", "\"\"") : "").append("\"");
            return csv.toString();
        }

        /**
         * Creates an AuditLogEntry from JSON string.
         *
         * @param json the JSON string
         * @return the AuditLogEntry object, or null if parsing fails
         */
        public static AuditLogEntry fromJSON(String json) {
            // Simple JSON parsing - in production use a proper JSON library
            try {
                AuditLogEntry entry = new AuditLogEntry();
                // Basic parsing implementation would go here
                return entry;
            } catch (Exception e) {
                System.err.println("Error parsing JSON: " + e.getMessage());
                return null;
            }
        }

        /**
         * Creates an AuditLogEntry from CSV string.
         *
         * @param csv the CSV string
         * @return the AuditLogEntry object, or null if parsing fails
         */
        public static AuditLogEntry fromCSV(String csv) {
            try {
                String[] parts = csv.split(",", 6);
                if (parts.length >= 6) {
                    AuditLogEntry entry = new AuditLogEntry();
                    entry.setTimestamp(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(parts[0]));
                    entry.setUserId(parts[1]);
                    entry.setEventType(SecurityEventType.valueOf(parts[2]));
                    entry.setSuccessful(Boolean.parseBoolean(parts[3]));
                    entry.setIpAddress(parts[4]);
                    entry.setDetails(parts[5].replaceAll("^\"|\"$", "").replace("\"\"", "\""));
                    return entry;
                }
            } catch (Exception e) {
                System.err.println("Error parsing CSV: " + e.getMessage());
            }
            return null;
        }

        // Getters and setters

        public Date getTimestamp() {
            return timestamp != null ? new Date(timestamp.getTime()) : null;
        }

        public void setTimestamp(Date timestamp) {
            this.timestamp = timestamp != null ? new Date(timestamp.getTime()) : null;
        }

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public SecurityEventType getEventType() {
            return eventType;
        }

        public void setEventType(SecurityEventType eventType) {
            this.eventType = eventType;
        }

        public boolean isSuccessful() {
            return successful;
        }

        public void setSuccessful(boolean successful) {
            this.successful = successful;
        }

        public String getIpAddress() {
            return ipAddress;
        }

        public void setIpAddress(String ipAddress) {
            this.ipAddress = ipAddress;
        }

        public String getDetails() {
            return details;
        }

        public void setDetails(String details) {
            this.details = details;
        }

        @Override
        public String toString() {
            return "AuditLogEntry{" +
                    "timestamp=" + timestamp +
                    ", userId='" + userId + '\'' +
                    ", eventType=" + eventType +
                    ", successful=" + successful +
                    ", ipAddress='" + ipAddress + '\'' +
                    ", details='" + details + '\'' +
                    '}';
        }
    }
}