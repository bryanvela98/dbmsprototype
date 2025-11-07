package com.dbms.query;

import java.util.*;

/**
 * Parsed representation of a CREATE TABLE query.
 * Handles parsing and validation of table creation statements.
 * Author: Bryan Vela
 */
public class CreateTableQuery extends ParsedQuery {

    private String tableName;
    private List<ColumnDefinition> columns;
    private String primaryKey;

    /**
     * Constructor
     *
     * @param originalQuery the original CREATE TABLE query string
     */
    public CreateTableQuery(String originalQuery) {
        super(QueryType.CREATE_TABLE, originalQuery);
        this.columns = new ArrayList<>();
        parseQuery();
    }

    /**
     * Gets the table name.
     *
     * @return the table name
     */
    public String getTableName() {
        return tableName;
    }

    /**
     * Gets the list of column definitions.
     *
     * @return the list of column definitions
     */
    public List<ColumnDefinition> getColumns() {
        return new ArrayList<>(columns);
    }

    /**
     * Gets the primary key column name.
     *
     * @return the primary key column name
     */
    public String getPrimaryKey() {
        return primaryKey;
    }

    /**
     * Validates the CREATE TABLE query.
     *
     * @return true if validation passes, false otherwise
     */
    @Override
    public boolean validate() {
        // Check if table name exists
        if (tableName == null || tableName.trim().isEmpty()) {
            setError("Table name is required");
            return false;
        }

        // Check if table name is valid
        if (!isValidIdentifier(tableName)) {
            setError("Invalid table name: " + tableName);
            return false;
        }

        // Check if columns exist
        if (columns.isEmpty()) {
            setError("At least one column is required");
            return false;
        }

        // Validate each column
        Set<String> columnNames = new HashSet<>();
        for (ColumnDefinition column : columns) {
            if (column.getName() == null || column.getName().trim().isEmpty()) {
                setError("Column name cannot be empty");
                return false;
            }

            if (!isValidIdentifier(column.getName())) {
                setError("Invalid column name: " + column.getName());
                return false;
            }

            if (columnNames.contains(column.getName().toLowerCase())) {
                setError("Duplicate column name: " + column.getName());
                return false;
            }
            columnNames.add(column.getName().toLowerCase());

            if (column.getDataType() == null || column.getDataType().trim().isEmpty()) {
                setError("Data type is required for column: " + column.getName());
                return false;
            }

            if (!isValidDataType(column.getDataType())) {
                setError("Invalid data type: " + column.getDataType());
                return false;
            }
        }

        // Validate primary key if specified
        if (primaryKey != null && !primaryKey.trim().isEmpty()) {
            boolean primaryKeyExists = false;
            for (ColumnDefinition column : columns) {
                if (column.getName().equalsIgnoreCase(primaryKey)) {
                    primaryKeyExists = true;
                    break;
                }
            }
            if (!primaryKeyExists) {
                setError("Primary key column does not exist: " + primaryKey);
                return false;
            }
        }

        this.isValid = true;
        return true;
    }

    /**
     * Parses the original query to extract table name, columns, and constraints.
     */
    private void parseQuery() {
        try {
            String query = originalQuery.trim();

            // Remove CREATE TABLE keywords (case insensitive)
            if (!query.toLowerCase().startsWith("create table")) {
                setError("Query must start with CREATE TABLE");
                return;
            }

            query = query.substring(12).trim(); // Remove "CREATE TABLE"

            // Extract table name
            int openParen = query.indexOf('(');
            if (openParen == -1) {
                setError("Missing column definitions");
                return;
            }

            this.tableName = query.substring(0, openParen).trim();

            // Extract column definitions
            int closeParen = query.lastIndexOf(')');
            if (closeParen == -1) {
                setError("Missing closing parenthesis");
                return;
            }

            String columnDefs = query.substring(openParen + 1, closeParen).trim();
            parseColumnDefinitions(columnDefs);

        } catch (Exception e) {
            setError("Error parsing query: " + e.getMessage());
        }
    }

    /**
     * Parses column definitions from the column definition string.
     *
     * @param columnDefs the column definitions string
     */
    private void parseColumnDefinitions(String columnDefs) {
        String[] parts = columnDefs.split(",");

        for (String part : parts) {
            part = part.trim();
            if (part.toLowerCase().startsWith("primary key")) {
                // Handle PRIMARY KEY constraint
                String pkDef = part.substring(11).trim();
                if (pkDef.startsWith("(") && pkDef.endsWith(")")) {
                    this.primaryKey = pkDef.substring(1, pkDef.length() - 1).trim();
                }
            } else {
                // Handle column definition
                parseColumnDefinition(part);
            }
        }
    }

    /**
     * Parses a single column definition.
     *
     * @param columnDef the column definition string
     */
    private void parseColumnDefinition(String columnDef) {
        String[] tokens = columnDef.trim().split("\\s+");
        if (tokens.length < 2) {
            setError("Invalid column definition: " + columnDef);
            return;
        }

        String columnName = tokens[0];
        String dataType = tokens[1];
        boolean isPrimaryKey = false;
        boolean isNotNull = false;
        int maxLength = 0;

        // Parse additional constraints
        for (int i = 2; i < tokens.length; i++) {
            String token = tokens[i].toLowerCase();
            if (token.equals("primary")) {
                if (i + 1 < tokens.length && tokens[i + 1].toLowerCase().equals("key")) {
                    isPrimaryKey = true;
                    this.primaryKey = columnName;
                    i++; // Skip "key"
                }
            } else if (token.equals("not")) {
                if (i + 1 < tokens.length && tokens[i + 1].toLowerCase().equals("null")) {
                    isNotNull = true;
                    i++; // Skip "null"
                }
            }
        }

        // Extract length for VARCHAR
        if (dataType.toLowerCase().startsWith("varchar")) {
            int openParen = dataType.indexOf('(');
            int closeParen = dataType.indexOf(')');
            if (openParen != -1 && closeParen != -1) {
                try {
                    maxLength = Integer.parseInt(dataType.substring(openParen + 1, closeParen));
                    dataType = "VARCHAR";
                } catch (NumberFormatException e) {
                    setError("Invalid VARCHAR length: " + dataType);
                    return;
                }
            }
        }

        ColumnDefinition column = new ColumnDefinition(columnName, dataType, maxLength, isNotNull, isPrimaryKey);
        columns.add(column);
    }

    /**
     * Validates if an identifier is valid (table/column name).
     *
     * @param identifier the identifier to validate
     * @return true if valid, false otherwise
     */
    private boolean isValidIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            return false;
        }

        String trimmed = identifier.trim();

        // Must start with letter or underscore
        if (!Character.isLetter(trimmed.charAt(0)) && trimmed.charAt(0) != '_') {
            return false;
        }

        // Can contain letters, digits, and underscores
        for (char c : trimmed.toCharArray()) {
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return false;
            }
        }

        return true;
    }

    /**
     * Validates if a data type is supported.
     *
     * @param dataType the data type to validate
     * @return true if valid, false otherwise
     */
    private boolean isValidDataType(String dataType) {
        if (dataType == null) {
            return false;
        }

        String type = dataType.toUpperCase();
        return type.equals("INTEGER") || type.equals("VARCHAR") ||
                type.equals("FLOAT") || type.equals("DATE") ||
                type.equals("BOOLEAN") || type.equals("INT") ||
                type.equals("STRING") || type.equals("TEXT");
    }

    @Override
    public String toString() {
        return "CreateTableQuery{" +
                "tableName='" + tableName + '\'' +
                ", columns=" + columns.size() +
                ", primaryKey='" + primaryKey + '\'' +
                ", isValid=" + isValid +
                '}';
    }

    /**
     * Inner class representing a column definition.
     */
    public static class ColumnDefinition {
        private String name;
        private String dataType;
        private int maxLength;
        private boolean isNotNull;
        private boolean isPrimaryKey;

        public ColumnDefinition(String name, String dataType, int maxLength, boolean isNotNull, boolean isPrimaryKey) {
            this.name = name;
            this.dataType = dataType;
            this.maxLength = maxLength;
            this.isNotNull = isNotNull;
            this.isPrimaryKey = isPrimaryKey;
        }

        // Getters
        public String getName() {
            return name;
        }

        public String getDataType() {
            return dataType;
        }

        public int getMaxLength() {
            return maxLength;
        }

        public boolean isNotNull() {
            return isNotNull;
        }

        public boolean isPrimaryKey() {
            return isPrimaryKey;
        }

        @Override
        public String toString() {
            return "ColumnDefinition{" +
                    "name='" + name + '\'' +
                    ", dataType='" + dataType + '\'' +
                    ", maxLength=" + maxLength +
                    ", isNotNull=" + isNotNull +
                    ", isPrimaryKey=" + isPrimaryKey +
                    '}';
        }
    }
}
