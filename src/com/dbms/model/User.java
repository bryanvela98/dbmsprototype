package com.dbms.model;

import com.dbms.util.Security;
import java.util.Date;

/**
 * User model class for DBMS authentication and authorization.
 * Provides secure password handling with hashing and salting using centralized
 * Security utilities.
 * Author: Bryan Vela
 */
public class User {

    private String userId;
    private String hashedPassword;
    private String salt;
    private String securityQuestion;
    private String encryptedAnswer;
    private String encryptionKey;
    private Date createdDate;
    private int failedLoginAttempts;
    private boolean isLocked;
    private static final int MAX_FAILED_ATTEMPTS = 3;

    /**
     * Default constructor.
     */
    public User() {
        this.createdDate = new Date();
        this.failedLoginAttempts = 0;
        this.isLocked = false;
    }

    /**
     * Constructor for new user registration.
     *
     * @param userId           the unique user identifier
     * @param plainPassword    the plain text password
     * @param securityQuestion the security question
     * @param answer           the answer to the security question
     */
    public User(String userId, String plainPassword, String securityQuestion, String answer) {
        this();

        // Validate inputs using Security class
        if (!Security.isValidUserId(userId)) {
            throw new IllegalArgumentException("Invalid user ID format");
        }

        if (!Security.isValidPassword(plainPassword)) {
            throw new IllegalArgumentException("Password does not meet security requirements");
        }

        this.userId = userId;
        this.securityQuestion = securityQuestion;
        initializeSecurityData(plainPassword, securityQuestion, answer);
    }

    // Authentication methods

    /**
     * Verifies a plain text password against the stored hashed password.
     *
     * @param plainPassword the plain text password to verify
     * @return true if password matches, false otherwise
     */
    public boolean verifyPassword(String plainPassword) {
        if (plainPassword == null || hashedPassword == null || salt == null) {
            return false;
        }

        return Security.verifyPassword(plainPassword, salt, hashedPassword);
    }

    /**
     * Verifies the security answer.
     *
     * @param answer the plain text answer to verify
     * @return true if answer matches, false otherwise
     */
    public boolean verifySecurityAnswer(String answer) {
        if (answer == null || encryptedAnswer == null || encryptionKey == null) {
            return false;
        }

        try {
            String decryptedStoredAnswer = Security.decrypt(encryptedAnswer, encryptionKey);
            return decryptedStoredAnswer != null &&
                    decryptedStoredAnswer.equalsIgnoreCase(answer.trim());
        } catch (Exception e) {
            System.err.println("Error verifying security answer: " + e.getMessage());
            return false;
        }
    }

    /**
     * Updates the user's password with a new plain text password.
     *
     * @param newPlainPassword the new plain text password
     */
    public void updatePassword(String newPlainPassword) {
        if (!Security.isValidPassword(newPlainPassword)) {
            throw new IllegalArgumentException("New password does not meet security requirements");
        }

        this.salt = Security.generateSalt();
        this.hashedPassword = Security.hashPassword(newPlainPassword, this.salt);
    }

    // ACCOUNT SECURITY METHODS

    /**
     * Increments the failed login attempts counter and locks account if threshold
     * reached.
     */
    public void incrementFailedAttempts() {
        this.failedLoginAttempts++;

        if (this.failedLoginAttempts >= MAX_FAILED_ATTEMPTS) {
            lockAccount();
        }
    }

    /**
     * Resets the failed login attempts counter.
     */
    public void resetFailedAttempts() {
        this.failedLoginAttempts = 0;
    }

    /**
     * Checks if the account is locked.
     *
     * @return true if the account is locked, false otherwise
     */
    public boolean isAccountLocked() {
        return isLocked;
    }

    /**
     * Locks the user account.
     */
    public void lockAccount() {
        this.isLocked = true;
    }

    /**
     * Unlocks the user account and resets failed attempts.
     */
    public void unlockAccount() {
        this.isLocked = false;
        resetFailedAttempts();
    }

    // Serialization methods for storage

    /**
     * Converts the user object to a delimited string for storage.
     *
     * @return the delimited string representation
     */
    public String toDelimitedString() {
        StringBuilder sb = new StringBuilder();

        sb.append(escapeDelimiters(userId != null ? userId : "")).append("|");
        sb.append(escapeDelimiters(hashedPassword != null ? hashedPassword : "")).append("|");
        sb.append(escapeDelimiters(salt != null ? salt : "")).append("|");
        sb.append(escapeDelimiters(securityQuestion != null ? securityQuestion : "")).append("|");
        sb.append(escapeDelimiters(encryptedAnswer != null ? encryptedAnswer : "")).append("|");
        sb.append(escapeDelimiters(encryptionKey != null ? encryptionKey : "")).append("|");
        sb.append(createdDate != null ? createdDate.getTime() : 0).append("|");
        sb.append(failedLoginAttempts).append("|");
        sb.append(isLocked);

        return sb.toString();
    }

    /**
     * Creates a User object from a delimited string.
     *
     * @param data the delimited string data
     * @return the User object, or null if parsing fails
     */
    public static User fromDelimitedString(String data) {
        if (data == null || data.trim().isEmpty()) {
            return null;
        }

        try {
            String[] parts = data.split("\\|", -1); // -1 to include empty strings

            if (parts.length != 10) {
                System.err.println("Invalid user data format: expected 10 parts, got " + parts.length);
                return null;
            }

            User user = new User();

            user.setUserId(unescapeDelimiters(parts[0]));
            user.setHashedPassword(unescapeDelimiters(parts[1]));
            user.setSalt(unescapeDelimiters(parts[2]));
            user.setSecurityQuestion(unescapeDelimiters(parts[3]));
            user.setEncryptedAnswer(unescapeDelimiters(parts[4]));
            user.setEncryptionKey(unescapeDelimiters(parts[5]));

            // Parse dates
            long createdTime = Long.parseLong(parts[6]);
            user.setCreatedDate(createdTime > 0 ? new Date(createdTime) : null);

            user.setFailedLoginAttempts(Integer.parseInt(parts[8]));
            user.setLocked(Boolean.parseBoolean(parts[9]));

            return user;
        } catch (Exception e) {
            System.err.println("Error parsing user data: " + e.getMessage());
            return null;
        }
    }

    // Helper method for constructor

    /**
     * Initializes security data for a new user.
     *
     * @param plainPassword    the plain text password
     * @param securityQuestion the security question
     * @param answer           the security answer
     */
    private void initializeSecurityData(String plainPassword, String securityQuestion, String answer) {
        try {
            // Generate salt and hash password using Security class
            this.salt = Security.generateSalt();
            this.hashedPassword = Security.hashPassword(plainPassword, this.salt);

            // Set the security question
            this.securityQuestion = securityQuestion;

            // Generate encryption key and encrypt security answer
            this.encryptionKey = Security.generateEncryptionKey();
            this.encryptedAnswer = Security.encrypt(answer.toLowerCase().trim(), this.encryptionKey);

        } catch (Exception e) {
            throw new RuntimeException("Error initializing security data: " + e.getMessage(), e);
        }
    }

    // HELPER METHODS FOR SERIALIZATION

    /**
     * Escapes delimiter characters in a string.
     *
     * @param input the input string
     * @return the escaped string
     */
    private String escapeDelimiters(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("|", "\\|")
                .replace("~", "\\~")
                .replace("^", "\\^");
    }

    /**
     * Unescapes delimiter characters in a string.
     *
     * @param input the escaped string
     * @return the unescaped string
     */
    private static String unescapeDelimiters(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\\|", "|")
                .replace("\\~", "~")
                .replace("\\^", "^");
    }

    // Getters and setters

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getHashedPassword() {
        return hashedPassword;
    }

    public void setHashedPassword(String hashedPassword) {
        this.hashedPassword = hashedPassword;
    }

    public String getSalt() {
        return salt;
    }

    public void setSalt(String salt) {
        this.salt = salt;
    }

    public String getSecurityQuestion() {
        return securityQuestion;
    }

    public void setSecurityQuestion(String securityQuestion) {
        this.securityQuestion = securityQuestion;
    }

    public String getEncryptedAnswer() {
        return encryptedAnswer;
    }

    public void setEncryptedAnswer(String encryptedAnswer) {
        this.encryptedAnswer = encryptedAnswer;
    }

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public Date getCreatedDate() {
        return createdDate != null ? new Date(createdDate.getTime()) : null;
    }

    public void setCreatedDate(Date createdDate) {
        this.createdDate = createdDate != null ? new Date(createdDate.getTime()) : null;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public void setFailedLoginAttempts(int failedLoginAttempts) {
        this.failedLoginAttempts = failedLoginAttempts;
    }

    public boolean isLocked() {
        return isLocked;
    }

    public void setLocked(boolean locked) {
        isLocked = locked;
    }

    public static int getMaxFailedAttempts() {
        return MAX_FAILED_ATTEMPTS;
    }

    @Override
    public String toString() {
        return "User{" +
                "userId='" + userId + '\'' +
                ", securityQuestion='" + securityQuestion + '\'' +
                ", createdDate=" + createdDate +
                ", failedLoginAttempts=" + failedLoginAttempts +
                ", isLocked=" + isLocked +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        User user = (User) obj;
        return userId != null ? userId.equals(user.userId) : user.userId == null;
    }

    @Override
    public int hashCode() {
        return userId != null ? userId.hashCode() : 0;
    }
}