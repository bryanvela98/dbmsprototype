package com.dbms.model;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;

/**
 * User model class for DBMS authentication and authorization.
 * Provides secure password handling with hashing and salting.
 * Author: Bryan Vela
 */

public class User {
    private String userId;
    private String hashedPassword;
    private String salt;
    private String securityQuestion;
    private String encryptedAnswer;
    private Date createdDate;
    private int failedLoginAttempts;
    private boolean isLocked;

    // Constructors

    /**
     * Default constructor.
     */
    public User() {
        this.createdDate = new Date();
        this.failedLoginAttempts = 0;
        this.isLocked = false;
    }

    /**
     * Constructor with user details.
     *
     * @param userId           the unique user identifier
     * @param plainPassword    the plain text password
     * @param securityQuestion the security question
     * @param answer           the answer to the security question
     */
    public User(String userId, String plainPassword, String securityQuestion, String answer) {
        this();
        this.userId = userId;
        this.securityQuestion = securityQuestion;
        setPassword(plainPassword);
        setSecurityAnswer(answer);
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

    // Business methods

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

        try {
            String hashedInput = hashPassword(plainPassword, salt);
            return hashedPassword.equals(hashedInput);
        } catch (Exception e) {
            System.err.println("Error verifying password: " + e.getMessage());
            return false;
        }
    }

    /**
     * Updates the user's password with a new plain text password.
     *
     * @param newPlainPassword the new plain text password
     */
    public void updatePassword(String newPlainPassword) {
        setPassword(newPlainPassword);
    }

    /**
     * Increments the failed login attempts counter.
     */
    public void incrementFailedAttempts() {
        this.failedLoginAttempts++;

        // Auto-lock account after 3 failed attempts (configurable)
        if (this.failedLoginAttempts >= 3) {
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

    /**
     * Verifies the security answer.
     *
     * @param plainAnswer the plain text answer to verify
     * @return true if answer matches, false otherwise
     */
    public boolean verifySecurityAnswer(String plainAnswer) {
        if (plainAnswer == null || encryptedAnswer == null) {
            return false;
        }

        try {
            String hashedAnswer = hashString(plainAnswer);
            return encryptedAnswer.equals(hashedAnswer);
        } catch (Exception e) {
            System.err.println("Error verifying security answer: " + e.getMessage());
            return false;
        }
    }


    // SERIALIZATION FOR STORAGE METHODS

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

            if (parts.length != 9) {
                System.err.println("Invalid user data format: expected 9 parts, got " + parts.length);
                return null;
            }

            User user = new User();

            user.setUserId(unescapeDelimiters(parts[0]));
            user.setHashedPassword(unescapeDelimiters(parts[1]));
            user.setSalt(unescapeDelimiters(parts[2]));
            user.setSecurityQuestion(unescapeDelimiters(parts[3]));
            user.setEncryptedAnswer(unescapeDelimiters(parts[4]));

            // Parse dates
            long createdTime = Long.parseLong(parts[5]);
            user.setCreatedDate(createdTime > 0 ? new Date(createdTime) : null);

            user.setFailedLoginAttempts(Integer.parseInt(parts[7]));
            user.setLocked(Boolean.parseBoolean(parts[8]));

            return user;
        } catch (Exception e) {
            System.err.println("Error parsing user data: " + e.getMessage());
            return null;
        }
    }

    // HELPER METHODS

    /**
     * Sets the password by hashing it with a new salt.
     *
     * @param plainPassword the plain text password
     */
    private void setPassword(String plainPassword) {
        if (plainPassword == null) {
            return;
        }

        try {
            this.salt = generateSalt();
            this.hashedPassword = hashPassword(plainPassword, this.salt);
        } catch (Exception e) {
            System.err.println("Error setting password: " + e.getMessage());
        }
    }

    /**
     * Sets the security answer by hashing it.
     *
     * @param plainAnswer the plain text answer
     */
    private void setSecurityAnswer(String plainAnswer) {
        if (plainAnswer == null) {
            return;
        }

        try {
            this.encryptedAnswer = hashString(plainAnswer.toLowerCase().trim());
        } catch (Exception e) {
            System.err.println("Error setting security answer: " + e.getMessage());
        }
    }

    /**
     * Generates a random salt for password hashing.
     *
     * @return the generated salt
     */
    private String generateSalt() {
        SecureRandom random = new SecureRandom();
        byte[] saltBytes = new byte[16];
        random.nextBytes(saltBytes);
        return Base64.getEncoder().encodeToString(saltBytes);
    }

    /**
     * Hashes a password with a salt using SHA-256.
     *
     * @param password the plain text password
     * @param salt     the salt
     * @return the hashed password
     */
    private String hashPassword(String password, String salt) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(salt.getBytes());
        byte[] hashedBytes = md.digest(password.getBytes());
        return Base64.getEncoder().encodeToString(hashedBytes);
    }

    /**
     * Hashes a string using SHA-256.
     *
     * @param input the input string
     * @return the hashed string
     */
    private String hashString(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hashedBytes = md.digest(input.getBytes());
        return Base64.getEncoder().encodeToString(hashedBytes);
    }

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
        return input.replace("|", "\\|").replace("~", "\\~");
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
        return input.replace("\\|", "|").replace("\\~", "~");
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
