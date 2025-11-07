package com.dbms.query;

import com.dbms.model.Column;
import com.dbms.model.Database;
import com.dbms.model.Table;
import com.dbms.storage.IStorageProvider;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Query validator for validating parsed SQL queries in the DBMS.
 * Performs semantic validation including table/column existence and constraint
 * checking.
 * Author: Bryan Vela
 */
public class QueryValidator {

    private IStorageProvider storageProvider;
    private Database currentDatabase;

    /**
     * Constructor
     *
     * @param storageProvider the storage provider for accessing database metadata
     */
    public QueryValidator(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.currentDatabase = null;
    }

    /**
     * Sets the current database context for validation.
     *
     * @param currentDatabase the current database
     */
    public void setCurrentDatabase(Database currentDatabase) {
        this.currentDatabase = currentDatabase;
    }

    /**
     * Sets the current database by name.
     *
     * @param databaseName the current database name
     */
    public void setCurrentDatabase(String databaseName) {
        if (databaseName != null && storageProvider != null) {
            try {
                this.currentDatabase = storageProvider.load("db_" + databaseName, Database.class);
            } catch (Exception e) {
                this.currentDatabase = null;
            }
        }
    }

    // MAIN VALIDATION METHOD

    /**
     * Validates a parsed query and returns validation results.
     *
     * @param query the parsed query to validate
     * @return validation result with errors and warnings
     */
    public ValidationResult validateQuery(ParsedQuery query) {
        if (query == null) {
            return ValidationResult.error("Query is null");
        }

        // First check if the query itself is valid
        if (!query.validate()) {
            return ValidationResult.error("Query syntax validation failed: " + query.getErrorMessage());
        }

        // Perform semantic validation based on query type
        switch (query.getQueryType()) {
            case CREATE_TABLE:
                return validateCreateTable((CreateTableQuery) query);
            case SELECT:
                return validateSelect((SelectQuery) query);
            case INSERT:
                return validateInsert((InsertQuery) query);
            case UPDATE:
                return validateUpdate((UpdateQuery) query);
            case DELETE:
                return validateDelete((DeleteQuery) query);
            case CREATE_DATABASE:
                return validateCreateDatabase(query);
            case USE_DATABASE:
                return validateUseDatabase(query);
            case SHOW_DATABASES:
            case DESCRIBE_TABLE:
                return ValidationResult.success(); // These queries don't need semantic validation
            default:
                return ValidationResult.error("Unsupported query type: " + query.getQueryType());
        }
    }

    // SPECIFIC VALIDATION METHODS

    /**
     * Validates CREATE TABLE query.
     */
    private ValidationResult validateCreateTable(CreateTableQuery query) {
        ValidationResult result = new ValidationResult();

        // Check if database is selected
        if (currentDatabase == null) {
            result.addError("No database selected. Use 'USE database_name' first.");
            return result;
        }

        String tableName = query.getTableName();
        List<CreateTableQuery.ColumnDefinition> columns = query.getColumns(); // Fix type

        // Validate table name
        if (!isValidTableName(tableName)) {
            result.addError("Invalid table name: " + tableName);
        }

        // Check if table already exists
        if (tableExists(tableName)) {
            result.addError("Table '" + tableName + "' already exists");
        }

        // Validate columns
        if (columns == null || columns.isEmpty()) {
            result.addError("Table must have at least one column");
        } else {
            Set<String> columnNames = new HashSet<>();
            int primaryKeyCount = 0;

            for (CreateTableQuery.ColumnDefinition column : columns) {
                String columnName = column.getName(); // Fix method name
                String dataType = column.getDataType();

                // Validate column name
                if (!isValidColumnName(columnName)) {
                    result.addError("Invalid column name: " + columnName);
                }

                // Check for duplicate column names
                if (columnNames.contains(columnName.toLowerCase())) {
                    result.addError("Duplicate column name: " + columnName);
                } else {
                    columnNames.add(columnName.toLowerCase());
                }

                // Validate data type
                if (!isValidDataType(dataType)) {
                    result.addError("Invalid data type for column '" + columnName + "': " + dataType);
                }

                // Count primary keys
                if (column.isPrimaryKey()) {
                    primaryKeyCount++;
                }

                // Validate VARCHAR length
                if ("VARCHAR".equalsIgnoreCase(dataType) && column.getMaxLength() > 0) {
                    if (column.getMaxLength() > 8000) {
                        result.addWarning(
                                "VARCHAR length for column '" + columnName + "' should be between 1 and 8000");
                    }
                }
            }

            // Check primary key constraints
            if (primaryKeyCount > 1) {
                result.addError("Table can have only one primary key");
            }

            if (primaryKeyCount == 0) {
                result.addWarning("Table has no primary key defined");
            }
        }

        return result;
    }

    /**
     * Validates SELECT query.
     */
    private ValidationResult validateSelect(SelectQuery query) {
        ValidationResult result = new ValidationResult();

        // Check if database is selected
        if (currentDatabase == null) {
            result.addError("No database selected. Use 'USE database_name' first.");
            return result;
        }

        String tableName = query.getTableName();
        List<String> selectedColumns = query.getSelectedColumns();

        // Validate table name
        if (!isValidTableName(tableName)) {
            result.addError("Invalid table name: " + tableName);
        }

        // Check if table exists
        if (!tableExists(tableName)) {
            result.addError("Table '" + tableName + "' does not exist");
            return result; // No point checking columns if table doesn't exist
        }

        // Validate selected columns
        if (selectedColumns != null && !selectedColumns.isEmpty()) {
            for (String columnName : selectedColumns) {
                if (!"*".equals(columnName) && !columnExists(tableName, columnName)) {
                    result.addError("Column '" + columnName + "' does not exist in table '" + tableName + "'");
                }
            }
        }

        // Validate WHERE clause if present
        String whereClause = query.getWhereClause();
        if (whereClause != null && !whereClause.trim().isEmpty()) {
            ValidationResult whereValidation = validateWhereClause(whereClause, tableName);
            result.merge(whereValidation);
        }

        return result;
    }

    /**
     * Validates INSERT query.
     */
    private ValidationResult validateInsert(InsertQuery query) {
        ValidationResult result = new ValidationResult();

        // Check if database is selected
        if (currentDatabase == null) {
            result.addError("No database selected. Use 'USE database_name' first.");
            return result;
        }

        String tableName = query.getTableName();
        List<String> columns = query.getColumns();
        List<Object> values = query.getValues();

        // Validate table name
        if (!isValidTableName(tableName)) {
            result.addError("Invalid table name: " + tableName);
        }

        // Check if table exists
        if (!tableExists(tableName)) {
            result.addError("Table '" + tableName + "' does not exist");
            return result;
        }

        // Load table to get column information
        Table table = loadTable(tableName);
        if (table == null) {
            result.addError("Unable to load table metadata for '" + tableName + "'");
            return result;
        }

        // If no columns specified, assume all columns in order
        List<String> targetColumns = columns;
        if (targetColumns == null || targetColumns.isEmpty()) {
            targetColumns = table.getColumnNames();
        }

        // Validate column count matches value count
        if (values == null || targetColumns.size() != values.size()) {
            result.addError("Column count (" + targetColumns.size() +
                    ") does not match value count (" + (values != null ? values.size() : 0) + ")");
        }

        // Validate each column exists and value is compatible
        for (int i = 0; i < targetColumns.size() && values != null && i < values.size(); i++) {
            String columnName = targetColumns.get(i);
            Object value = values.get(i);

            if (!columnExists(tableName, columnName)) {
                result.addError("Column '" + columnName + "' does not exist in table '" + tableName + "'");
                continue;
            }

            // Get column metadata
            Column column = table.getColumn(columnName);
            if (column != null) {
                // Validate NOT NULL constraint
                if (column.isNotNull() && value == null) {
                    result.addError("Column '" + columnName + "' cannot be NULL");
                }

                // Validate data type compatibility (basic check)
                if (value != null && !isValueCompatibleWithType(value, column.getDataType())) {
                    result.addWarning(
                            "Value '" + value + "' may not be compatible with column type " + column.getDataType());
                }
            }
        }

        return result;
    }

    /**
     * Validates UPDATE query.
     */
    private ValidationResult validateUpdate(UpdateQuery query) {
        ValidationResult result = new ValidationResult();

        // Check if database is selected
        if (currentDatabase == null) {
            result.addError("No database selected. Use 'USE database_name' first.");
            return result;
        }

        String tableName = query.getTableName();

        // Validate table name and existence
        if (!isValidTableName(tableName)) {
            result.addError("Invalid table name: " + tableName);
        }

        if (!tableExists(tableName)) {
            result.addError("Table '" + tableName + "' does not exist");
        }

        // Additional UPDATE-specific validation would go here
        // (SET clause validation, WHERE clause validation, etc.)

        return result;
    }

    /**
     * Validates DELETE query.
     */
    private ValidationResult validateDelete(DeleteQuery query) {
        ValidationResult result = new ValidationResult();

        // Check if database is selected
        if (currentDatabase == null) {
            result.addError("No database selected. Use 'USE database_name' first.");
            return result;
        }

        String tableName = query.getTableName();

        // Validate table name and existence
        if (!isValidTableName(tableName)) {
            result.addError("Invalid table name: " + tableName);
        }

        if (!tableExists(tableName)) {
            result.addError("Table '" + tableName + "' does not exist");
        }

        // Validate WHERE clause if present
        String whereClause = query.getWhereClause();
        if (whereClause != null && !whereClause.trim().isEmpty()) {
            ValidationResult whereValidation = validateWhereClause(whereClause, tableName);
            result.merge(whereValidation);
        } else {
            result.addWarning("DELETE without WHERE clause will remove all rows from the table");
        }

        return result;
    }

    /**
     * Validates CREATE DATABASE query.
     */
    private ValidationResult validateCreateDatabase(ParsedQuery query) {
        ValidationResult result = new ValidationResult();

        // Extract database name from query
        String[] tokens = query.getOriginalQuery().split("\\s+");
        if (tokens.length < 3) {
            result.addError("Invalid CREATE DATABASE syntax");
            return result;
        }

        String dbName = tokens[2];

        // Validate database name
        if (!isValidDatabaseName(dbName)) {
            result.addError("Invalid database name: " + dbName);
        }

        // Check if database already exists
        if (databaseExists(dbName)) {
            result.addError("Database '" + dbName + "' already exists");
        }

        return result;
    }

    /**
     * Validates USE DATABASE query.
     */
    private ValidationResult validateUseDatabase(ParsedQuery query) {
        ValidationResult result = new ValidationResult();

        // Extract database name from query
        String[] tokens = query.getOriginalQuery().split("\\s+");
        if (tokens.length < 2) {
            result.addError("Invalid USE syntax");
            return result;
        }

        String dbName = tokens[1];

        // Validate database name
        if (!isValidDatabaseName(dbName)) {
            result.addError("Invalid database name: " + dbName);
        }

        // Check if database exists
        if (!databaseExists(dbName)) {
            result.addError("Database '" + dbName + "' does not exist");
        }

        return result;
    }

    /**
     * Validates WHERE clause.
     */
    private ValidationResult validateWhereClause(String whereClause, String tableName) {
        ValidationResult result = new ValidationResult();

        try {
            WhereClauseParser parser = new WhereClauseParser();
            List<WhereClauseParser.WhereCondition> conditions = parser.parseWhereClause(whereClause);

            for (WhereClauseParser.WhereCondition condition : conditions) {
                String columnName = condition.getColumn();
                if (!columnExists(tableName, columnName)) {
                    result.addError(
                            "Column '" + columnName + "' in WHERE clause does not exist in table '" + tableName + "'");
                }
            }
        } catch (Exception e) {
            result.addError("Invalid WHERE clause: " + e.getMessage());
        }

        return result;
    }

    // Helper validation methods

    /**
     * Validates if a table name is valid.
     */
    private boolean isValidTableName(String tableName) {
        return isValidIdentifier(tableName);
    }

    /**
     * Validates if a column name is valid.
     */
    private boolean isValidColumnName(String columnName) {
        return isValidIdentifier(columnName);
    }

    /**
     * Validates if a database name is valid.
     */
    private boolean isValidDatabaseName(String databaseName) {
        return isValidIdentifier(databaseName);
    }

    /**
     * Validates if an identifier (table, column, database name) is valid.
     */
    private boolean isValidIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            return false;
        }

        // Must start with letter or underscore, contain only letters, digits,
        // underscores
        return Pattern.matches("^[a-zA-Z_][a-zA-Z0-9_]*$", identifier);
    }

    /**
     * Validates if a data type is valid.
     */
    private boolean isValidDataType(String dataType) {
        if (dataType == null) {
            return false;
        }

        String upperType = dataType.toUpperCase();
        return Arrays.asList("INTEGER", "VARCHAR", "FLOAT", "DATE", "BOOLEAN", "INT", "STRING", "TEXT")
                .contains(upperType);
    }

    /**
     * Checks if a table exists in the current database.
     */
    private boolean tableExists(String tableName) {
        if (currentDatabase == null || storageProvider == null) {
            return false;
        }

        try {
            String tableKey = currentDatabase.getDatabaseName() + "_" + tableName;
            Table table = storageProvider.load(tableKey, Table.class);
            return table != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Checks if a column exists in a table.
     */
    private boolean columnExists(String tableName, String columnName) {
        Table table = loadTable(tableName);
        if (table == null) {
            return false;
        }

        return table.getColumn(columnName) != null;
    }

    /**
     * Checks if a database exists.
     */
    private boolean databaseExists(String databaseName) {
        if (storageProvider == null) {
            return false;
        }

        try {
            Database db = storageProvider.load("db_" + databaseName, Database.class);
            return db != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Loads a table from storage.
     */
    private Table loadTable(String tableName) {
        if (currentDatabase == null || storageProvider == null) {
            return null;
        }

        try {
            String tableKey = currentDatabase.getDatabaseName() + "_" + tableName;
            return storageProvider.load(tableKey, Table.class);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Checks if a value is compatible with a data type.
     */
    private boolean isValueCompatibleWithType(Object value, String dataType) {
        if (value == null) {
            return true; // NULL is compatible with any type
        }

        String upperType = dataType.toUpperCase();

        switch (upperType) {
            case "INTEGER":
            case "INT":
                return value instanceof Integer ||
                        (value instanceof String && isInteger((String) value));
            case "FLOAT":
                return value instanceof Float || value instanceof Double ||
                        (value instanceof String && isFloat((String) value));
            case "VARCHAR":
            case "STRING":
            case "TEXT":
                return true; // Any value can be converted to string
            case "DATE":
                return value instanceof Date ||
                        (value instanceof String && isValidDateString((String) value));
            case "BOOLEAN":
                return value instanceof Boolean ||
                        (value instanceof String && isBooleanString((String) value));
            default:
                return true; // Unknown types are assumed compatible
        }
    }

    // HELPER METHODS

    private boolean isInteger(String str) {
        try {
            @SuppressWarnings("unused")
            int result = Integer.parseInt(str);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isFloat(String str) {
        try {
            @SuppressWarnings("unused")
            float result = Float.parseFloat(str);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isValidDateString(String str) {
        // Simple date validation - could be more sophisticated
        return str.matches("\\d{4}-\\d{2}-\\d{2}");
    }

    private boolean isBooleanString(String str) {
        return "true".equalsIgnoreCase(str) || "false".equalsIgnoreCase(str) ||
                "1".equals(str) || "0".equals(str);
    }

    /**
     * Validation result class representing the outcome of query validation.
     */
    public static class ValidationResult {
        private boolean valid;
        private List<String> errors;
        private List<String> warnings;

        /**
         * Constructor for ValidationResult.
         */
        public ValidationResult() {
            this.valid = true;
            this.errors = new ArrayList<>();
            this.warnings = new ArrayList<>();
        }

        /**
         * Constructor with initial validity.
         */
        public ValidationResult(boolean valid) {
            this();
            this.valid = valid;
        }

        /**
         * Factory method for successful validation.
         */
        public static ValidationResult success() {
            return new ValidationResult(true);
        }

        /**
         * Factory method for validation with error.
         */
        public static ValidationResult error(String errorMessage) {
            ValidationResult result = new ValidationResult(false);
            result.addError(errorMessage);
            return result;
        }

        /**
         * Factory method for validation with warning.
         */
        public static ValidationResult warning(String warningMessage) {
            ValidationResult result = new ValidationResult(true);
            result.addWarning(warningMessage);
            return result;
        }

        /**
         * Adds an error message.
         */
        public void addError(String error) {
            this.errors.add(error);
            this.valid = false;
        }

        /**
         * Adds a warning message.
         */
        public void addWarning(String warning) {
            this.warnings.add(warning);
        }

        /**
         * Merges another validation result into this one.
         */
        public void merge(ValidationResult other) {
            if (other != null) {
                this.errors.addAll(other.errors);
                this.warnings.addAll(other.warnings);
                this.valid = this.valid && other.valid;
            }
        }

        // Getters

        public boolean isValid() {
            return valid;
        }

        public List<String> getErrors() {
            return new ArrayList<>(errors);
        }

        public List<String> getWarnings() {
            return new ArrayList<>(warnings);
        }

        public boolean hasErrors() {
            return !errors.isEmpty();
        }

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }

        public String getErrorMessage() {
            return String.join("; ", errors);
        }

        public String getWarningMessage() {
            return String.join("; ", warnings);
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("ValidationResult{valid=").append(valid);

            if (hasErrors()) {
                sb.append(", errors=").append(errors);
            }

            if (hasWarnings()) {
                sb.append(", warnings=").append(warnings);
            }

            sb.append("}");
            return sb.toString();
        }
    }
}