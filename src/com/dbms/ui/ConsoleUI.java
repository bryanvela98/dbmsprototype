package com.dbms.ui;

import com.dbms.controller.DBMSController;
import com.dbms.query.ParsedQuery;
import com.dbms.query.QueryExecutor;
import com.dbms.query.QueryParser;
import com.dbms.query.QueryResult;
import com.dbms.security.AuditLogger;
import com.dbms.security.AuditLogger.SecurityEventType;
import com.dbms.security.Authentication;
import com.dbms.storage.IStorageProvider;
import com.dbms.storage.StorageManager;
import java.io.Console;
import java.util.*;

/**
 * Console-based user interface for the DBMS.
 * Provides interactive command-line interface for database operations.
 * Author: Bryan Vela
 */
public class ConsoleUI {

    // Core dependencies
    private final DBMSController controller;
    private final Authentication authentication;
    private final QueryParser queryParser;
    private final QueryExecutor queryExecutor;
    private final AuditLogger auditLogger;

    // Session management
    private String currentSessionId;
    private String currentUserId;
    private String currentDatabaseName;
    private boolean isLoggedIn;
    private final Scanner scanner;

    // UI State
    private final Map<String, String> commandHistory;
    private boolean showPrompt;
    private String customPrompt;
    private boolean applicationRunning;

    // Constants
    private static final String APP_NAME = "DBMS Console";
    private static final String VERSION = "1.0.0";
    private static final String DEFAULT_PROMPT = "dbms> ";

    /**
     * Constructor for ConsoleUI.
     *
     * @param controller the DBMS controller
     */
    public ConsoleUI(DBMSController controller) {
        this.controller = controller;
        // Create a default storage manager for dependencies
        IStorageProvider storageProvider = new StorageManager("./storage");

        this.authentication = new Authentication(storageProvider);
        this.queryParser = new QueryParser();
        this.queryExecutor = new QueryExecutor(storageProvider);
        this.auditLogger = new AuditLogger(storageProvider);

        this.scanner = new Scanner(System.in);
        this.commandHistory = new LinkedHashMap<>();
        this.showPrompt = true;
        this.customPrompt = DEFAULT_PROMPT;
        this.isLoggedIn = false;
        this.applicationRunning = false;

    }

    // Main Application Flow

    /**
     * Starts the main application.
     */
    public void startApplication() {
        applicationRunning = true;
        displayBanner();

        if (!isLoggedIn) {
            showLoginMenu();
        }

        if (isLoggedIn) {
            showMainMenu();
            applicationLoop();
        }
    }

    /**
     * Shows the main menu after login.
     */
    public void showMainMenu() {
        if (!validateUserLoggedIn()) {
            return;
        }

        displayWelcomeMessage();
        showMainDashboard();
    }

    /**
     * Main application loop.
     */
    private void applicationLoop() {
        while (applicationRunning && isLoggedIn) {
            try {
                displayPrompt();
                String input = readUserInput();

                if (input != null && !input.trim().isEmpty()) {
                    addToHistory(input);
                    parseAndExecuteCommand(input.trim());
                }
            } catch (Exception e) {
                printError("An error occurred: " + e.getMessage());
            }
        }
    }

    /**
     * Shuts down the application.
     */
    public void shutdown() {
        printMessage("Shutting down DBMS...");

        if (isLoggedIn) {
            handleLogout();
        }

        if (scanner != null) {
            scanner.close();
        }

        applicationRunning = false;
        printMessage("Goodbye!");
    }

    // Authentication Flow

    /**
     * Handles user login.
     */
    private void handleLogin() {
        printMessage("\n=== User Login ===");

        String username = readUserInput("Username: ");
        if (username == null || username.trim().isEmpty()) {
            printError("Username cannot be empty.");
            return;
        }

        String password = readPasswordInput("Password: ");
        if (password == null) {
            printError("Password cannot be empty.");
            return;
        }

        try {
            boolean loginSuccess = authentication.validateLoginAttempt(username, password);

            if (loginSuccess) {
                this.currentUserId = username;
                this.isLoggedIn = true;
                this.currentSessionId = generateSessionId();

                printSuccess("Login successful! Welcome, " + username);
                displayLastLoginInfo(username);

                // Log the login
                auditLogger.logLoginAttempt(username, true);

            } else {
                printError("Invalid username or password.");
                auditLogger.logLoginAttempt(username, false);
            }
        } catch (Exception e) {
            printError("Login failed: " + e.getMessage());
        }
    }

    /**
     * Handles user logout.
     */
    private void handleLogout() {
        if (!isLoggedIn) {
            printWarning("No user is currently logged in.");
            return;
        }

        try {
            // Log the logout
            auditLogger.logSecurityEvent(currentUserId, SecurityEventType.LOGIN_SUCCESS, "User logout");

            printMessage("Logging out user: " + currentUserId);

            this.currentUserId = null;
            this.currentSessionId = null;
            this.currentDatabaseName = null;
            this.isLoggedIn = false;

            // Clear database context in query executor
            queryExecutor.setCurrentDatabase(null);

            printSuccess("Logout successful.");

        } catch (Exception e) {
            printError("Error during logout: " + e.getMessage());
        }
    }

    /**
     * Handles user registration.
     */
    private void handleUserRegistration() {
        printMessage("\n=== User Registration ===");

        String username = readUserInput("Enter username: ");
        if (username == null || username.trim().isEmpty()) {
            printError("Username cannot be empty.");
            return;
        }

        String password = readPasswordInput("Enter password: ");
        if (password == null || password.isEmpty()) {
            printError("Password cannot be empty.");
            return;
        }

        String confirmPassword = readPasswordInput("Confirm password: ");
        if (!password.equals(confirmPassword)) {
            printError("Passwords do not match.");
            return;
        }

        String email = readUserInput("Enter email (optional): ");
        String securityQuestion = readUserInput("What is your favorite color?");
        try {
            boolean success = authentication.registerUser(username, password, securityQuestion, email);

            if (success) {
                printSuccess("User registration successful! You can now log in.");
            } else {
                printError("Registration failed. Username may already exist.");
            }
        } catch (Exception e) {
            printError("Registration error: " + e.getMessage());
        }
    }

    /**
     * Handles password recovery.
     */
    private void handlePasswordRecovery() {
        printMessage("\n=== Password Recovery ===");

        String username = readUserInput("Enter username: ");
        if (username == null || username.trim().isEmpty()) {
            printError("Username cannot be empty.");
            return;
        }

        try {
            // This would typically send an email or use security questions
            printMessage("Password recovery request submitted for: " + username);
            printMessage("Please contact system administrator for password reset.");
        } catch (Exception e) {
            printError("Password recovery error: " + e.getMessage());
        }
    }

    /**
     * Displays welcome message after login.
     */
    private void displayWelcomeMessage() {
        printMessage("\n" + "=".repeat(50));
        printMessage("Welcome to " + APP_NAME + ", " + currentUserId + "!");
        printMessage("Session ID: " + currentSessionId);
        if (currentDatabaseName != null) {
            printMessage("Current Database: " + currentDatabaseName);
        }
        printMessage("Type 'HELP' for available commands.");
        printMessage("=".repeat(50));
    }

    /**
     * Displays last login information.
     */
    private void displayLastLoginInfo(String userId) {
        // This would typically show last login time from user records
        printMessage("Last login: " + new Date());
    }

    // Database Operations (Basic)

    /**
     * Handles database creation.
     */
    private void handleCreateDatabase(String command) {
        if (!validateUserLoggedIn())
            return;

        // Parse database name from command: "CREATE DATABASE <name>"
        String[] parts = command.split("\\s+", 3);
        if (parts.length < 3) {
            printError("Invalid syntax. Usage: CREATE DATABASE <name>");
            return;
        }

        String dbName = parts[2].trim();
        if (dbName.isEmpty()) {
            printError("Database name cannot be empty.");
            return;
        }

        try {
            boolean success = controller.createDatabase(dbName, currentUserId);
            if (success) {
                printSuccess("Database '" + dbName + "' created successfully.");
                auditLogger.logSecurityEvent(currentUserId, SecurityEventType.QUERY_EXECUTED,
                        "Created database: " + dbName);
            } else {
                printError("Failed to create database '" + dbName + "'.");
            }
        } catch (Exception e) {
            printError("Error creating database: " + e.getMessage());
        }
    }

    /**
     * Handles database selection.
     */
    private void handleUseDatabase(String command) {
        if (!validateUserLoggedIn())
            return;

        // Parse database name from command: "USE <name>"
        String[] parts = command.split("\\s+", 2);
        if (parts.length < 2) {
            printError("Invalid syntax. Usage: USE <database_name>");
            return;
        }

        String dbName = parts[1].trim();
        if (dbName.isEmpty()) {
            printError("Database name cannot be empty.");
            return;
        }

        try {
            boolean success = controller.selectDatabase(dbName, currentUserId);
            if (success) {
                this.currentDatabaseName = dbName;
                // Set the current database in the query executor
                queryExecutor.setCurrentDatabase(dbName);
                updatePrompt();
                printSuccess("Now using database '" + dbName + "'.");
            } else {
                printError("Database '" + dbName + "' not found or access denied.");
            }
        } catch (Exception e) {
            printError("Error selecting database: " + e.getMessage());
        }
    }

    /**
     * Handles showing databases.
     */
    private void handleShowDatabases() {
        if (!validateUserLoggedIn())
            return;

        try {
            List<String> databases = controller.getDatabaseList(currentUserId);

            if (databases.isEmpty()) {
                printMessage("No databases found.");
            } else {
                printMessage("\nAvailable Databases:");
                printMessage("-".repeat(20));
                for (String db : databases) {
                    printMessage("- " + db);
                }
            }
        } catch (Exception e) {
            printError("Error retrieving databases: " + e.getMessage());
        }
    }

    /**
     * Handles table creation.
     */
    private void handleCreateTable(String command) {
        if (!validateDatabaseSelected())
            return;

        // The command is the full CREATE TABLE statement
        if (command.trim().isEmpty()) {
            printError("CREATE TABLE statement cannot be empty.");
            return;
        }

        // Check if it's a complete CREATE TABLE statement
        if (!command.contains("(") || !command.contains(")")) {
            printError("Invalid CREATE TABLE syntax.");
            printMessage("Usage: CREATE TABLE <table_name> (<column_definitions>)");
            printMessage("Example: CREATE TABLE users (id INTEGER PRIMARY KEY, name VARCHAR(50), email STRING)");
            printMessage("Supported data types: INTEGER, INT, VARCHAR(n), STRING, FLOAT, DATE, BOOLEAN");
            return;
        }

        processQuery(command);
    }

    /**
     * Handles showing tables.
     */
    private void handleShowTables() {
        if (!validateDatabaseSelected())
            return;

        try {
            List<String> tables = controller.getTableList(currentDatabaseName);

            if (tables.isEmpty()) {
                printMessage("No tables found in database '" + currentDatabaseName + "'.");
            } else {
                printMessage("\nTables in '" + currentDatabaseName + "':");
                printMessage("-".repeat(30));
                for (String table : tables) {
                    printMessage("- " + table);
                }
            }
        } catch (Exception e) {
            printError("Error retrieving tables: " + e.getMessage());
        }
    }

    /**
     * Handles table description.
     */
    private void handleDescribeTable(String command) {
        if (!validateDatabaseSelected())
            return;

        // Parse table name from command: "DESCRIBE <table_name>"
        String[] parts = command.split("\\s+", 2);
        if (parts.length < 2) {
            printError("Invalid syntax. Usage: DESCRIBE <table_name>");
            return;
        }

        String tableName = parts[1].trim();
        if (tableName.isEmpty()) {
            printError("Table name cannot be empty.");
            return;
        }

        try {
            // This would show table structure
            printMessage("Describing table: " + tableName);
            // Implementation would depend on how table metadata is stored
            printMessage("Feature not yet implemented.");
        } catch (Exception e) {
            printError("Error describing table: " + e.getMessage());
        }
    }

    // Data Operations (Basic - No Transactions)

    /**
     * Handles data insertion.
     */
    private void handleInsertData() {
        if (!validateDatabaseSelected())
            return;

        printMessage("Enter INSERT statement:");
        String insertStatement = readUserInput();

        if (insertStatement == null || insertStatement.trim().isEmpty()) {
            printError("INSERT statement cannot be empty.");
            return;
        }

        processQuery(insertStatement);
    }

    /**
     * Handles data selection.
     */
    private void handleSelectData() {
        if (!validateDatabaseSelected())
            return;

        printMessage("Enter SELECT statement:");
        String selectStatement = readUserInput();

        if (selectStatement == null || selectStatement.trim().isEmpty()) {
            printError("SELECT statement cannot be empty.");
            return;
        }

        processQuery(selectStatement);
    }

    /**
     * Handles data update.
     */
    private void handleUpdateData() {
        if (!validateDatabaseSelected())
            return;

        printMessage("Enter UPDATE statement:");
        String updateStatement = readUserInput();

        if (updateStatement == null || updateStatement.trim().isEmpty()) {
            printError("UPDATE statement cannot be empty.");
            return;
        }

        processQuery(updateStatement);
    }

    /**
     * Handles data deletion.
     */
    private void handleDeleteData() {
        if (!validateDatabaseSelected())
            return;

        String deleteStatement = readUserInput("Enter DELETE statement: ");

        if (deleteStatement == null || deleteStatement.trim().isEmpty()) {
            printError("DELETE statement cannot be empty.");
            return;
        }

        if (confirmAction("Are you sure you want to execute this DELETE statement? (y/N): ")) {
            processQuery(deleteStatement);
        } else {
            printMessage("DELETE operation cancelled.");
        }
    }

    // Query Processing

    /**
     * Handles direct query input.
     */
    private void handleDirectQuery() {
        if (!validateDatabaseSelected())
            return;

        printMessage("Enter SQL query (end with semicolon):");
        StringBuilder queryBuilder = new StringBuilder();
        String line;

        while (!(line = readUserInput()).trim().endsWith(";")) {
            queryBuilder.append(line).append(" ");
        }
        queryBuilder.append(line);

        String query = queryBuilder.toString().trim();
        if (!query.isEmpty()) {
            processQuery(query);
        }
    }

    /**
     * Processes a query string.
     */
    private void processQuery(String queryString) {
        try {
            // Parse the query first
            ParsedQuery parsedQuery = queryParser.parseQuery(queryString);

            // Execute the parsed query
            QueryResult result = queryExecutor.executeQuery(parsedQuery);
            displayQueryResult(result);

            // Log the query
            auditLogger.logQueryExecution(currentUserId, queryString, result.isSuccess());

        } catch (Exception e) {
            handleQueryError("Query execution failed: " + e.getMessage());
        }
    }

    /**
     * Displays query result.
     */
    private void displayQueryResult(QueryResult result) {
        if (result == null) {
            printError("No result returned from query.");
            return;
        }

        if (result.isSuccess()) {
            printSuccess("Query executed successfully.");

            if (result.hasData()) {
                displayTableData(result.getResultData(), result.getColumnNames());
            }

            if (result.getAffectedRows() > 0) {
                printMessage("Rows affected: " + result.getAffectedRows());
            }

            if (result.getMessage() != null) {
                printMessage(result.getMessage());
            }
        } else {
            printError("Query failed: " + result.getMessage());
        }
    }

    /**
     * Handles query errors.
     */
    private void handleQueryError(String error) {
        printError(error);
    }

    // System Commands

    /**
     * Shows help information.
     */
    private void handleShowHelp() {
        String input = readUserInput(
                "Enter help topic (general/database/query/system) or press Enter for general help: ");

        if (input == null || input.trim().isEmpty() || input.equalsIgnoreCase("general")) {
            showGeneralHelp();
        } else {
            switch (input.toLowerCase()) {
                case "database":
                    showDatabaseHelp();
                    break;
                case "query":
                    showQueryHelp();
                    break;
                case "system":
                    showSystemHelp();
                    break;
                default:
                    showGeneralHelp();
            }
        }
    }

    /**
     * Shows system status.
     */
    private void handleShowStatus() {
        printMessage("\n=== System Status ===");
        printMessage("Application: " + APP_NAME + " v" + VERSION);
        printMessage("User: " + (currentUserId != null ? currentUserId : "Not logged in"));
        printMessage("Session: " + (currentSessionId != null ? currentSessionId : "None"));
        printMessage("Database: " + (currentDatabaseName != null ? currentDatabaseName : "None selected"));
        printMessage("Login Status: " + (isLoggedIn ? "Logged in" : "Logged out"));
        printMessage("Commands in history: " + commandHistory.size());
    }

    /**
     * Shows system users (admin only).
     */
    private void handleShowUsers() {
        if (!validateUserLoggedIn())
            return;

        // This would typically require admin privileges
        printMessage("Show Users feature requires administrator privileges.");
    }

    /**
     * Clears the screen.
     */
    private void handleClearScreen() {
        // Clear screen (works on most terminals)
        System.out.print("\033[2J\033[H");
        System.out.flush();
    }

    /**
     * Shows command history.
     */
    private void handleCommandHistory() {
        showCommandHistory();
    }

    // Input/Output Management

    /**
     * Reads user input.
     */
    private String readUserInput() {
        return scanner.nextLine();
    }

    /**
     * Reads user input with custom prompt.
     */
    private String readUserInput(String prompt) {
        System.out.print(prompt);
        return scanner.nextLine();
    }

    /**
     * Reads password input (attempts to hide input).
     */
    private String readPasswordInput() {
        return readPasswordInput("Password: ");
    }

    /**
     * Reads password input with custom prompt.
     */
    private String readPasswordInput(String prompt) {
        Console console = System.console();
        if (console != null) {
            char[] password = console.readPassword(prompt);
            return new String(password);
        } else {
            // Fallback for IDEs without console support
            System.out.print(prompt);
            return scanner.nextLine();
        }
    }

    /**
     * Prints a regular message.
     */
    private void printMessage(String message) {
        System.out.println(message);
    }

    /**
     * Prints an error message.
     */
    private void printError(String error) {
        System.err.println("ERROR: " + error);
    }

    /**
     * Prints a success message.
     */
    private void printSuccess(String message) {
        System.out.println("SUCCESS: " + message);
    }

    /**
     * Prints a warning message.
     */
    private void printWarning(String warning) {
        System.out.println("WARNING: " + warning);
    }

    // Command Processing

    /**
     * Parses and executes user command.
     */
    private void parseAndExecuteCommand(String input) {
        String command = input.toUpperCase().trim();

        if (isSystemCommand(command)) {
            executeSystemCommand(command, input);
        } else if (isDatabaseCommand(command)) {
            executeDatabaseCommand(command, input);
        } else if (isQueryCommand(command)) {
            processQuery(input);
        } else {
            printError("Unknown command: " + input);
            printMessage("Type 'HELP' for available commands.");
        }
    }

    /**
     * Checks if command is a system command.
     */
    private boolean isSystemCommand(String command) {
        return command.startsWith("HELP") || command.equals("?") ||
                command.equals("STATUS") || command.equals("CLEAR") ||
                command.equals("HISTORY") || command.equals("EXIT") ||
                command.equals("QUIT") || command.equals("LOGOUT");
    }

    /**
     * Checks if command is a database command.
     */
    private boolean isDatabaseCommand(String command) {
        return command.startsWith("CREATE DATABASE") ||
                command.startsWith("USE ") ||
                command.equals("SHOW DATABASES") ||
                command.startsWith("CREATE TABLE") ||
                command.equals("SHOW TABLES") ||
                command.startsWith("DESCRIBE ");
    }

    /**
     * Checks if command is a query command.
     */
    private boolean isQueryCommand(String command) {
        return command.startsWith("SELECT") ||
                command.startsWith("INSERT") ||
                command.startsWith("UPDATE") ||
                command.startsWith("DELETE");
    }

    /**
     * Executes system commands.
     */
    private void executeSystemCommand(String command, String fullInput) {
        switch (command) {
            case "HELP":
            case "?":
                handleShowHelp();
                break;
            case "STATUS":
                handleShowStatus();
                break;
            case "CLEAR":
                handleClearScreen();
                break;
            case "HISTORY":
                handleCommandHistory();
                break;
            case "EXIT":
            case "QUIT":
                applicationRunning = false;
                break;
            case "LOGOUT":
                handleLogout();
                if (!isLoggedIn) {
                    applicationRunning = false;
                }
                break;
        }
    }

    /**
     * Executes database commands.
     */
    private void executeDatabaseCommand(String command, String fullInput) {
        if (command.startsWith("CREATE DATABASE")) {
            handleCreateDatabase(command);
        } else if (command.startsWith("USE ")) {
            handleUseDatabase(command);
        } else if (command.equals("SHOW DATABASES")) {
            handleShowDatabases();
        } else if (command.startsWith("CREATE TABLE")) {
            handleCreateTable(command);
        } else if (command.equals("SHOW TABLES")) {
            handleShowTables();
        } else if (command.startsWith("DESCRIBE ")) {
            handleDescribeTable(command);
        }
    }

    // Display Helpers

    /**
     * Displays the command prompt.
     */
    private void displayPrompt() {
        if (showPrompt) {
            System.out.print(customPrompt);
        }
    }

    /**
     * Displays application banner.
     */
    private void displayBanner() {
        System.out.println();
        System.out.println("=".repeat(60));
        System.out.println("    " + APP_NAME + " v" + VERSION);
        System.out.println("    Database Management System Console Interface");
        System.out.println("    Author: Bryan Vela");
        System.out.println("=".repeat(60));
        System.out.println();
    }

    /**
     * Displays menu options.
     */
    private void displayMenu() {
        printMessage("\nAvailable Commands:");
        printMessage("- HELP                    : Show help information");
        printMessage("- STATUS                  : Show system status");
        printMessage("- CREATE DATABASE <name>  : Create a new database");
        printMessage("- USE <database>          : Select a database");
        printMessage("- SHOW DATABASES          : List all databases");
        printMessage("- SHOW TABLES             : List tables in current database");
        printMessage("- SELECT/INSERT/UPDATE/DELETE : Execute SQL queries");
        printMessage("- LOGOUT                  : Log out current user");
        printMessage("- EXIT                    : Exit application");
    }

    /**
     * Displays table data in formatted output.
     */
    private void displayTableData(List<Map<String, Object>> data, List<String> columns) {
        if (data == null || data.isEmpty()) {
            printMessage("No data to display.");
            return;
        }

        // Calculate column widths
        Map<String, Integer> colWidths = new HashMap<>();
        for (String col : columns) {
            colWidths.put(col, col.length());
        }

        for (Map<String, Object> row : data) {
            for (String col : columns) {
                Object value = row.get(col);
                String strValue = value != null ? value.toString() : "NULL";
                colWidths.put(col, Math.max(colWidths.get(col), strValue.length()));
            }
        }

        // Print header
        printMessage("");
        for (String col : columns) {
            System.out.printf("%-" + (colWidths.get(col) + 2) + "s", col);
        }
        System.out.println();

        // Print separator
        for (String col : columns) {
            System.out.print("-".repeat(colWidths.get(col) + 2));
        }
        System.out.println();

        // Print data
        for (Map<String, Object> row : data) {
            for (String col : columns) {
                Object value = row.get(col);
                String strValue = value != null ? value.toString() : "NULL";
                System.out.printf("%-" + (colWidths.get(col) + 2) + "s", strValue);
            }
            System.out.println();
        }

        printMessage("\nRows: " + data.size());
    }

    /**
     * Displays current user information.
     */
    private void displayUserInfo() {
        if (isLoggedIn) {
            printMessage("User: " + currentUserId);
            printMessage("Session: " + currentSessionId);
        } else {
            printMessage("No user logged in.");
        }
    }

    /**
     * Displays current database information.
     */
    private void displayDatabaseInfo() {
        if (currentDatabaseName != null) {
            printMessage("Current Database: " + currentDatabaseName);
        } else {
            printMessage("No database selected.");
        }
    }

    // Validation Helpers

    /**
     * Validates that a user is logged in.
     */
    private boolean validateUserLoggedIn() {
        if (!isLoggedIn) {
            printError("Please log in first.");
            return false;
        }
        return true;
    }

    /**
     * Validates that a database is selected.
     */
    private boolean validateDatabaseSelected() {
        if (!validateUserLoggedIn()) {
            return false;
        }

        if (currentDatabaseName == null) {
            printError("Please select a database first using 'USE <database_name>'.");
            return false;
        }
        return true;
    }

    /**
     * Validates command format.
     */
    private boolean validateCommand(String command) {
        return command != null && !command.trim().isEmpty();
    }

    /**
     * Confirms an action with the user.
     */
    private boolean confirmAction(String message) {
        String response = readUserInput(message);
        return response != null && (response.equalsIgnoreCase("y") || response.equalsIgnoreCase("yes"));
    }

    // History Management

    /**
     * Adds command to history.
     */
    private void addToHistory(String command) {
        String timestamp = new Date().toString();
        commandHistory.put(timestamp, command);

        // Keep only last 50 commands
        if (commandHistory.size() > 50) {
            String firstKey = commandHistory.keySet().iterator().next();
            commandHistory.remove(firstKey);
        }
    }

    /**
     * Shows command history.
     */
    private void showCommandHistory() {
        if (commandHistory.isEmpty()) {
            printMessage("No commands in history.");
            return;
        }

        printMessage("\nCommand History:");
        printMessage("-".repeat(40));

        int count = 1;
        for (Map.Entry<String, String> entry : commandHistory.entrySet()) {
            printMessage(count + ". " + entry.getValue() + " (" + entry.getKey() + ")");
            count++;
        }
    }

    /**
     * Clears command history.
     */
    private void clearHistory() {
        commandHistory.clear();
        printMessage("Command history cleared.");
    }

    // Help System

    /**
     * Shows general help.
     */
    private void showGeneralHelp() {
        printMessage("\n=== DBMS Console Help ===");
        printMessage("");
        printMessage("Available command categories:");
        printMessage("  database - Database management commands");
        printMessage("  query    - SQL query commands");
        printMessage("  system   - System and utility commands");
        printMessage("");
        printMessage("Common commands:");
        printMessage("  HELP [topic]        - Show help information");
        printMessage("  STATUS              - Show system status");
        printMessage("  USE <database>      - Select database");
        printMessage("  SHOW DATABASES      - List databases");
        printMessage("  SHOW TABLES         - List tables");
        printMessage("  EXIT/QUIT           - Exit application");
        printMessage("");
        printMessage("Type 'HELP <topic>' for specific help on a topic.");
    }

    /**
     * Shows database help.
     */
    private void showDatabaseHelp() {
        printMessage("\n=== Database Commands Help ===");
        printMessage("");
        printMessage("CREATE DATABASE <name>      - Create a new database");
        printMessage("USE <database_name>         - Switch to a database");
        printMessage("SHOW DATABASES              - List all databases");
        printMessage("CREATE TABLE <definition>   - Create a new table");
        printMessage("SHOW TABLES                 - List tables in current database");
        printMessage("DESCRIBE <table_name>       - Show table structure");
        printMessage("");
        printMessage("Examples:");
        printMessage("  CREATE DATABASE mydb");
        printMessage("  USE mydb");
        printMessage("  CREATE TABLE users (id INT, name VARCHAR(50))");
    }

    /**
     * Shows query help.
     */
    private void showQueryHelp() {
        printMessage("\n=== SQL Query Commands Help ===");
        printMessage("");
        printMessage("SELECT * FROM <table>                    - Select all data");
        printMessage("SELECT <columns> FROM <table>            - Select specific columns");
        printMessage("SELECT * FROM <table> WHERE <condition>  - Select with condition");
        printMessage("INSERT INTO <table> VALUES (...)         - Insert new data");
        printMessage("UPDATE <table> SET <col>=<val> WHERE ... - Update existing data");
        printMessage("DELETE FROM <table> WHERE <condition>    - Delete data");
        printMessage("");
        printMessage("Examples:");
        printMessage("  SELECT * FROM users");
        printMessage("  INSERT INTO users VALUES (1, 'John')");
        printMessage("  UPDATE users SET name='Jane' WHERE id=1");
        printMessage("  DELETE FROM users WHERE id=1");
    }

    /**
     * Shows system help.
     */
    private void showSystemHelp() {
        printMessage("\n=== System Commands Help ===");
        printMessage("");
        printMessage("HELP [topic]    - Show help information");
        printMessage("STATUS          - Display system status");
        printMessage("CLEAR           - Clear the screen");
        printMessage("HISTORY         - Show command history");
        printMessage("LOGOUT          - Log out current user");
        printMessage("EXIT/QUIT       - Exit the application");
        printMessage("");
        printMessage("Session Information:");
        printMessage("  Current User: " + (currentUserId != null ? currentUserId : "None"));
        printMessage("  Current DB:   " + (currentDatabaseName != null ? currentDatabaseName : "None"));
    }

    // Menu Systems

    /**
     * Shows login menu.
     */
    private void showLoginMenu() {
        while (!isLoggedIn && applicationRunning) {
            printMessage("\n=== Login Menu ===");
            printMessage("1. Login");
            printMessage("2. Register");
            printMessage("3. Password Recovery");
            printMessage("4. Exit");

            String choice = readUserInput("Enter your choice (1-4): ");

            switch (choice) {
                case "1":
                    handleLogin();
                    break;
                case "2":
                    handleUserRegistration();
                    break;
                case "3":
                    handlePasswordRecovery();
                    break;
                case "4":
                    applicationRunning = false;
                    break;
                default:
                    printError("Invalid choice. Please enter 1-4.");
            }
        }
    }

    /**
     * Shows main dashboard after login.
     */
    private void showMainDashboard() {
        displayUserInfo();
        displayDatabaseInfo();
        displayMenu();
    }

    // Utility Methods

    /**
     * Generates a session ID.
     */
    private String generateSessionId() {
        return "session_" + System.currentTimeMillis() + "_" + Math.random();
    }

    /**
     * Updates the prompt based on current context.
     */
    private void updatePrompt() {
        if (currentDatabaseName != null) {
            customPrompt = currentDatabaseName + "> ";
        } else {
            customPrompt = DEFAULT_PROMPT;
        }
    }
}
