package com.dbms.security;

import com.dbms.model.User;
import com.dbms.storage.IStorageProvider;
import com.dbms.util.CaptchaGenerator;
import java.util.*;

/**
 * Authentication service for user management and login processes.
 * Handles user registration, login validation, and account security.
 * Author: Bryan Vela
 */
public class Authentication {

    private IStorageProvider storageProvider;
    private SessionManager sessionManager;
    private CaptchaGenerator captchaGenerator;
    private Map<String, User> userCache; // For performance

    // Constructor

    /**
     * Constructor for Authentication service.
     *
     * @param storageProvider the storage provider for user data persistence
     */
    public Authentication(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.sessionManager = SessionManager.getInstance();
        this.captchaGenerator = new CaptchaGenerator();
        this.userCache = new HashMap<>();
        loadAllUsers();
    }

    // REGISTRATION METHODS

    /**
     * Registers a new user in the system.
     *
     * @param userId           the user ID
     * @param password         the password
     * @param securityQuestion the security question
     * @param answer           the security answer
     * @return true if registration successful, false otherwise
     */
    public boolean registerUser(String userId, String password, String securityQuestion, String answer) {
        if (userExists(userId)) {
            return false;
        }

        try {
            User newUser = new User(userId, password, securityQuestion, answer);
            boolean saved = saveUser(newUser);

            if (saved) {
                userCache.put(userId, newUser);
            }

            return saved;
        } catch (Exception e) {
            System.err.println("Error registering user: " + e.getMessage());
            return false;
        }
    }

    /**
     * Checks if a user exists in the system.
     *
     * @param userId the user ID to check
     * @return true if user exists, false otherwise
     */
    public boolean userExists(String userId) {
        return userCache.containsKey(userId) || loadUser(userId) != null;
    }

    // LOGIN METHODS

    /**
     * Attempts to log in a user with provided credentials and captcha.
     *
     * @param userId        the user ID
     * @param password      the password
     * @param captchaAnswer the captcha answer
     * @return the login result
     */
    public LoginResult attemptLogin(String userId, String password, String captchaAnswer) {
        // Validate captcha first
        if (!captchaGenerator.validateAnswer(captchaAnswer)) {
            return LoginResult.CAPTCHA_FAILED;
        }

        // Load user
        User user = loadUser(userId);
        if (user == null) {
            return LoginResult.USER_NOT_FOUND;
        }

        // Check if account is locked
        if (isAccountLocked(userId)) {
            return LoginResult.ACCOUNT_LOCKED;
        }

        // Validate credentials
        if (!validateLoginAttempt(userId, password)) {
            handleFailedLogin(userId);
            return LoginResult.INVALID_CREDENTIALS;
        }

        // Successful login
        handleSuccessfulLogin(userId);
        return LoginResult.SUCCESS;
    }

    /**
     * Generates a captcha for login process.
     *
     * @return the captcha challenge string
     */
    public String generateLoginCaptcha() {
        return captchaGenerator.generateChallenge();
    }

    /**
     * Validates user credentials.
     *
     * @param userId   the user ID
     * @param password the password
     * @return true if credentials are valid, false otherwise
     */
    public boolean validateLoginAttempt(String userId, String password) {
        User user = loadUser(userId);
        if (user == null) {
            return false;
        }

        return user.verifyPassword(password);
    }

    // USER MANAGEMENT METHODS

    /**
     * Loads a user from storage.
     *
     * @param userId the user ID
     * @return the User object, or null if not found
     */
    public User loadUser(String userId) {
        // Check cache first
        if (userCache.containsKey(userId)) {
            return userCache.get(userId);
        }

        // Load from storage using correct method signature
        try {
            String userKey = "user_" + userId;
            User user = storageProvider.load(userKey, User.class);
            if (user != null) {
                userCache.put(userId, user);
            }
            return user;
        } catch (Exception e) {
            System.err.println("Error loading user: " + e.getMessage());
            return null;
        }
    }

    /**
     * Saves a user to storage.
     *
     * @param user the user to save
     * @return true if save successful, false otherwise
     */
    public boolean saveUser(User user) {
        if (user == null || user.getUserId() == null) {
            return false;
        }

        try {
            String userKey = "user_" + user.getUserId();
            boolean saved = storageProvider.save(userKey, user);
            if (saved) {
                userCache.put(user.getUserId(), user);
            }
            return saved;
        } catch (Exception e) {
            System.err.println("Error saving user: " + e.getMessage());
            return false;
        }
    }

    /**
     * Deletes a user from the system.
     *
     * @param userId the user ID to delete
     * @return true if deletion successful, false otherwise
     */
    public boolean deleteUser(String userId) {
        try {
            String userKey = "user_" + userId;
            boolean deleted = storageProvider.delete(userKey);
            if (deleted) {
                userCache.remove(userId);
            }
            return deleted;
        } catch (Exception e) {
            System.err.println("Error deleting user: " + e.getMessage());
            return false;
        }
    }

    // ACCOUNT SECURITY METHODS

    /**
     * Unlocks a user account.
     *
     * @param userId the user ID to unlock
     * @return true if unlock successful, false otherwise
     */
    public boolean unlockUserAccount(String userId) {
        User user = loadUser(userId);
        if (user == null) {
            return false;
        }

        user.unlockAccount();
        return saveUser(user);
    }

    /**
     * Gets a list of all locked user accounts.
     *
     * @return list of locked users
     */
    public List<User> getLockedAccounts() {
        List<User> lockedUsers = new ArrayList<>();

        for (User user : userCache.values()) {
            if (user.isAccountLocked()) {
                lockedUsers.add(user);
            }
        }

        return lockedUsers;
    }

    // RESULT AND DATA CLASSES

    /**
     * Enum representing possible login results.
     */
    public enum LoginResult {
        SUCCESS,
        INVALID_CREDENTIALS,
        ACCOUNT_LOCKED,
        CAPTCHA_FAILED,
        USER_NOT_FOUND,
        SYSTEM_ERROR
    }

    // INTERNAL METHODS

    /**
     * Loads all users from storage into cache.
     */
    private void loadAllUsers() {
        try {
            List<User> users = storageProvider.loadAll("user_*", User.class);
            userCache.clear();

            for (User user : users) {
                if (user != null && user.getUserId() != null) {
                    userCache.put(user.getUserId(), user);
                }
            }
        } catch (Exception e) {
            System.err.println("Error loading all users: " + e.getMessage());
        }
    }

    /**
     * Checks if a user account is locked.
     *
     * @param userId the user ID to check
     * @return true if account is locked, false otherwise
     */
    private boolean isAccountLocked(String userId) {
        User user = loadUser(userId);
        return user != null && user.isAccountLocked();
    }

    /**
     * Handles a failed login attempt.
     *
     * @param userId the user ID that failed login
     */
    private void handleFailedLogin(String userId) {
        User user = loadUser(userId);
        if (user != null) {
            user.incrementFailedAttempts();
            saveUser(user);
        }
    }

    /**
     * Handles a successful login.
     *
     * @param userId the user ID that successfully logged in
     */
    private void handleSuccessfulLogin(String userId) {
        User user = loadUser(userId);
        if (user != null) {
            user.resetFailedAttempts();
            saveUser(user);

            // Create session
            sessionManager.createSession(userId);
        }
    }
}