package com.dbms.query;

import java.util.*;
import java.util.regex.Pattern;

/**
 * SQL query parser for the DBMS.
 * Parses SQL statements into specific ParsedQuery objects with validation.
 * Author: Bryan Vela
 */
public class QueryParser {

    private static final Map<String, QueryType> KEYWORDS = new HashMap<>();
    private static final Set<String> RESERVED_WORDS = new HashSet<>();
    private static final Map<String, String> DATA_TYPE_ALIASES = new HashMap<>();

    // Static initialization
    static {
        KEYWORDS.put("SHOW", QueryType.SHOW_DATABASES);
        KEYWORDS.put("USE", QueryType.USE_DATABASE);
        KEYWORDS.put("CREATE", QueryType.CREATE_DATABASE);
        KEYWORDS.put("SELECT", QueryType.SELECT);
        KEYWORDS.put("INSERT", QueryType.INSERT);
        KEYWORDS.put("UPDATE", QueryType.UPDATE);
        KEYWORDS.put("DELETE", QueryType.DELETE);
        KEYWORDS.put("DESCRIBE", QueryType.DESCRIBE_TABLE);
        KEYWORDS.put("BEGIN", QueryType.BEGIN_TRANSACTION);
        KEYWORDS.put("COMMIT", QueryType.COMMIT);
        KEYWORDS.put("ROLLBACK", QueryType.ROLLBACK);

        // Add reserved words
        RESERVED_WORDS.addAll(Arrays.asList("SELECT", "FROM", "WHERE", "INSERT",
                "INTO", "VALUES", "CREATE", "TABLE", "DATABASE", "PRIMARY", "KEY",
                "NOT", "NULL", "DEFAULT", "INT", "INTEGER", "VARCHAR", "FLOAT", "DATE"));

        // Data type aliases
        DATA_TYPE_ALIASES.put("INT", "INTEGER");
        DATA_TYPE_ALIASES.put("STRING", "VARCHAR");
    }

    // Main parsing methods

    /**
     * Parses a SQL query string into a specific ParsedQuery object.
     *
     * @param queryString the SQL query to parse
     * @return the parsed query object
     */
    public ParsedQuery parseQuery(String queryString) {
        if (queryString == null || queryString.trim().isEmpty()) {
            ParsedQuery invalidQuery = new InvalidQuery("Empty query string");
            return invalidQuery;
        }

        String normalizedQuery = queryString.trim();
        QueryType queryType = identifyQueryType(normalizedQuery);

        try {
            switch (queryType) {
                case CREATE_TABLE:
                    return parseCreateTable(normalizedQuery);
                case SELECT:
                    return parseSelect(normalizedQuery);
                case INSERT:
                    return parseInsert(normalizedQuery);
                case UPDATE:
                    return parseUpdate(normalizedQuery);
                case DELETE:
                    return parseDelete(normalizedQuery);
                case SHOW_DATABASES:
                    return parseShow(normalizedQuery);
                case USE_DATABASE:
                    return parseUse(normalizedQuery);
                case DESCRIBE_TABLE:
                    return parseDescribe(normalizedQuery);
                default:
                    return new InvalidQuery("Unsupported query type: " + queryType);
            }
        } catch (Exception e) {
            return new InvalidQuery("Error parsing query: " + e.getMessage());
        }
    }

    /**
     * Identifies the type of SQL query from the query string.
     *
     * @param queryString the SQL query
     * @return the identified query type
     */
    public QueryType identifyQueryType(String queryString) {
        List<String> tokens = tokenize(queryString);

        if (tokens.isEmpty()) {
            return QueryType.UNKNOWN;
        }

        String firstKeyword = tokens.get(0).toUpperCase();

        // Handle CREATE statements (CREATE TABLE vs CREATE DATABASE)
        if ("CREATE".equals(firstKeyword) && tokens.size() > 1) {
            String secondKeyword = tokens.get(1).toUpperCase();
            if ("TABLE".equals(secondKeyword)) {
                return QueryType.CREATE_TABLE;
            } else if ("DATABASE".equals(secondKeyword)) {
                return QueryType.CREATE_DATABASE;
            }
        }

        return KEYWORDS.getOrDefault(firstKeyword, QueryType.UNKNOWN);
    }

    // Specific parsers

    /**
     * Parses a CREATE TABLE statement.
     *
     * @param query the CREATE TABLE query
     * @return the parsed CreateTableQuery object
     */
    private CreateTableQuery parseCreateTable(String query) {
        CreateTableQuery createQuery = new CreateTableQuery(query);

        List<String> tokens = tokenize(query);

        if (tokens.size() < 4 ||
                !tokens.get(0).equalsIgnoreCase("CREATE") ||
                !tokens.get(1).equalsIgnoreCase("TABLE")) {
            createQuery.setError("Invalid CREATE TABLE syntax");
            return createQuery;
        }

        // Extract table name
        String tableName = tokens.get(2);
        if (!validateTableName(tableName)) {
            createQuery.setError("Invalid table name: " + tableName);
            return createQuery;
        }

        // Find column definitions (between parentheses)
        int startParen = -1, endParen = -1;
        for (int i = 0; i < tokens.size(); i++) {
            if (tokens.get(i).startsWith("(")) {
                startParen = i;
            }
            if (tokens.get(i).endsWith(")")) {
                endParen = i;
                break;
            }
        }

        if (startParen == -1 || endParen == -1) {
            createQuery.setError("Missing column definitions");
            return createQuery;
        }

        List<ColumnDefinition> columns = parseColumnDefinitions(tokens, startParen);
        if (columns.isEmpty()) {
            createQuery.setError("No valid column definitions found");
            return createQuery;
        }

        // Set parsed values using reflection or setter methods
        try {
            java.lang.reflect.Field tableNameField = CreateTableQuery.class.getDeclaredField("tableName");
            tableNameField.setAccessible(true);
            tableNameField.set(createQuery, tableName);

            java.lang.reflect.Field columnsField = CreateTableQuery.class.getDeclaredField("columns");
            columnsField.setAccessible(true);
            columnsField.set(createQuery, columns);

        } catch (Exception e) {
            createQuery.setError("Error setting parsed values: " + e.getMessage());
            return createQuery;
        }

        return createQuery;
    }

    /**
     * Parses a SELECT statement.
     *
     * @param query the SELECT query
     * @return the parsed SelectQuery object
     */
    private SelectQuery parseSelect(String query) {
        SelectQuery selectQuery = new SelectQuery(query);

        List<String> tokens = tokenize(query);

        if (tokens.isEmpty() || !tokens.get(0).equalsIgnoreCase("SELECT")) {
            selectQuery.setError("Invalid SELECT syntax");
            return selectQuery;
        }

        try {
            // Find FROM keyword
            int fromIndex = -1;
            for (int i = 0; i < tokens.size(); i++) {
                if (tokens.get(i).equalsIgnoreCase("FROM")) {
                    fromIndex = i;
                    break;
                }
            }

            if (fromIndex == -1) {
                selectQuery.setError("Missing FROM clause");
                return selectQuery;
            }

            // Extract selected columns
            List<String> selectedColumns = new ArrayList<>();
            for (int i = 1; i < fromIndex; i++) {
                String token = tokens.get(i);
                if (!token.equals(",")) {
                    selectedColumns.add(token);
                }
            }

            // Extract table name
            if (fromIndex + 1 >= tokens.size()) {
                selectQuery.setError("Missing table name after FROM");
                return selectQuery;
            }

            String tableName = tokens.get(fromIndex + 1);

            // Extract WHERE clause if present
            String whereClause = null;
            int whereIndex = -1;
            for (int i = fromIndex + 2; i < tokens.size(); i++) {
                if (tokens.get(i).equalsIgnoreCase("WHERE")) {
                    whereIndex = i;
                    break;
                }
            }

            if (whereIndex != -1 && whereIndex + 1 < tokens.size()) {
                StringBuilder whereSb = new StringBuilder();
                for (int i = whereIndex + 1; i < tokens.size(); i++) {
                    if (tokens.get(i).equalsIgnoreCase("ORDER")) {
                        break;
                    }
                    whereSb.append(tokens.get(i)).append(" ");
                }
                whereClause = whereSb.toString().trim();
            }

            // Set parsed values using reflection
            java.lang.reflect.Field selectedColumnsField = SelectQuery.class.getDeclaredField("selectedColumns");
            selectedColumnsField.setAccessible(true);
            selectedColumnsField.set(selectQuery, selectedColumns);

            java.lang.reflect.Field tableNameField = SelectQuery.class.getDeclaredField("tableName");
            tableNameField.setAccessible(true);
            tableNameField.set(selectQuery, tableName);

            java.lang.reflect.Field whereClauseField = SelectQuery.class.getDeclaredField("whereClause");
            whereClauseField.setAccessible(true);
            whereClauseField.set(selectQuery, whereClause);

        } catch (Exception e) {
            selectQuery.setError("Error parsing SELECT query: " + e.getMessage());
        }

        return selectQuery;
    }

    /**
     * Parses an INSERT statement.
     *
     * @param query the INSERT query
     * @return the parsed InsertQuery object
     */
    private InsertQuery parseInsert(String query) {
        InsertQuery insertQuery = new InsertQuery(query);

        List<String> tokens = tokenize(query);

        if (tokens.size() < 4 ||
                !tokens.get(0).equalsIgnoreCase("INSERT") ||
                !tokens.get(1).equalsIgnoreCase("INTO")) {
            insertQuery.setError("Invalid INSERT syntax");
            return insertQuery;
        }

        try {
            String tableName = tokens.get(2);

            // Find VALUES keyword
            int valuesIndex = -1;
            for (int i = 0; i < tokens.size(); i++) {
                if (tokens.get(i).equalsIgnoreCase("VALUES")) {
                    valuesIndex = i;
                    break;
                }
            }

            if (valuesIndex == -1) {
                insertQuery.setError("Missing VALUES clause");
                return insertQuery;
            }

            // Extract values (simplified parsing)
            List<Object> values = new ArrayList<>();
            for (int i = valuesIndex + 1; i < tokens.size(); i++) {
                String token = tokens.get(i);
                if (!token.equals("(") && !token.equals(")") && !token.equals(",")) {
                    values.add(parseValue(token, "VARCHAR")); // Default to VARCHAR for now
                }
            }

            // Set parsed values using reflection
            java.lang.reflect.Field tableNameField = InsertQuery.class.getDeclaredField("tableName");
            tableNameField.setAccessible(true);
            tableNameField.set(insertQuery, tableName);

            java.lang.reflect.Field valuesField = InsertQuery.class.getDeclaredField("values");
            valuesField.setAccessible(true);
            valuesField.set(insertQuery, values);

        } catch (Exception e) {
            insertQuery.setError("Error parsing INSERT query: " + e.getMessage());
        }

        return insertQuery;
    }

    /**
     * Parses an UPDATE statement.
     *
     * @param query the UPDATE query
     * @return the parsed UpdateQuery object
     */
    private UpdateQuery parseUpdate(String query) {
        UpdateQuery updateQuery = new UpdateQuery(query);

        List<String> tokens = tokenize(query);

        if (tokens.size() < 4 || !tokens.get(0).equalsIgnoreCase("UPDATE")) {
            updateQuery.setError("Invalid UPDATE syntax");
            return updateQuery;
        }

        // Basic parsing - would need more sophisticated implementation
        try {
            String tableName = tokens.get(1);

            java.lang.reflect.Field tableNameField = UpdateQuery.class.getDeclaredField("tableName");
            tableNameField.setAccessible(true);
            tableNameField.set(updateQuery, tableName);

        } catch (Exception e) {
            updateQuery.setError("Error parsing UPDATE query: " + e.getMessage());
        }

        return updateQuery;
    }

    /**
     * Parses a DELETE statement.
     *
     * @param query the DELETE query
     * @return the parsed DeleteQuery object
     */
    private DeleteQuery parseDelete(String query) {
        DeleteQuery deleteQuery = new DeleteQuery(query);

        List<String> tokens = tokenize(query);

        if (tokens.size() < 4 ||
                !tokens.get(0).equalsIgnoreCase("DELETE") ||
                !tokens.get(1).equalsIgnoreCase("FROM")) {
            deleteQuery.setError("Invalid DELETE syntax");
            return deleteQuery;
        }

        try {
            String tableName = tokens.get(2);

            java.lang.reflect.Field tableNameField = DeleteQuery.class.getDeclaredField("tableName");
            tableNameField.setAccessible(true);
            tableNameField.set(deleteQuery, tableName);

        } catch (Exception e) {
            deleteQuery.setError("Error parsing DELETE query: " + e.getMessage());
        }

        return deleteQuery;
    }

    /**
     * Parses a SHOW statement.
     *
     * @param query the SHOW query
     * @return the parsed query object
     */
    private ParsedQuery parseShow(String query) {
        return new SimpleQuery(QueryType.SHOW_DATABASES, query);
    }

    /**
     * Parses a USE statement.
     *
     * @param query the USE query
     * @return the parsed query object
     */
    private ParsedQuery parseUse(String query) {
        return new SimpleQuery(QueryType.USE_DATABASE, query);
    }

    /**
     * Parses a DESCRIBE statement.
     *
     * @param query the DESCRIBE query
     * @return the parsed query object
     */
    private ParsedQuery parseDescribe(String query) {
        return new SimpleQuery(QueryType.DESCRIBE_TABLE, query);
    }

    // Utility methods

    /**
     * Tokenizes a SQL query string.
     *
     * @param query the SQL query
     * @return list of tokens
     */
    private List<String> tokenize(String query) {
        List<String> tokens = new ArrayList<>();

        // Simple tokenization - split by spaces but handle quoted strings
        String[] parts = query.split("\\s+");

        for (String part : parts) {
            if (!part.trim().isEmpty()) {
                tokens.add(part.trim());
            }
        }

        return tokens;
    }

    /**
     * Normalizes data type names using aliases.
     *
     * @param dataType the data type to normalize
     * @return the normalized data type
     */
    private String normalizeDataType(String dataType) {
        String upperType = dataType.toUpperCase();
        return DATA_TYPE_ALIASES.getOrDefault(upperType, upperType);
    }

    /**
     * Validates if a string is a valid identifier.
     *
     * @param identifier the identifier to validate
     * @return true if valid, false otherwise
     */
    private boolean isValidIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            return false;
        }

        // Check if it's a reserved word
        if (RESERVED_WORDS.contains(identifier.toUpperCase())) {
            return false;
        }

        // Must start with letter or underscore, contain only letters, digits,
        // underscores
        return Pattern.matches("^[a-zA-Z_][a-zA-Z0-9_]*$", identifier);
    }

    /**
     * Validates if a string is a valid data type.
     *
     * @param dataType the data type to validate
     * @return true if valid, false otherwise
     */
    private boolean isValidDataType(String dataType) {
        String normalized = normalizeDataType(dataType);
        return Arrays.asList("INTEGER", "VARCHAR", "FLOAT", "DATE", "BOOLEAN").contains(normalized);
    }

    /**
     * Parses a string value into the appropriate Java type.
     *
     * @param value    the string value
     * @param dataType the expected data type
     * @return the parsed value
     */
    private Object parseValue(String value, String dataType) {
        if (value == null) {
            return null;
        }

        // Remove quotes if present
        if ((value.startsWith("'") && value.endsWith("'")) ||
                (value.startsWith("\"") && value.endsWith("\""))) {
            value = value.substring(1, value.length() - 1);
        }

        String normalizedType = normalizeDataType(dataType);

        try {
            switch (normalizedType) {
                case "INTEGER":
                    return Integer.parseInt(value);
                case "FLOAT":
                    return Float.parseFloat(value);
                case "BOOLEAN":
                    return Boolean.parseBoolean(value);
                case "VARCHAR":
                default:
                    return value;
            }
        } catch (NumberFormatException e) {
            return value; // Return as string if parsing fails
        }
    }

    // Validation helpers

    /**
     * Validates a table name.
     *
     * @param tableName the table name to validate
     * @return true if valid, false otherwise
     */
    private boolean validateTableName(String tableName) {
        return isValidIdentifier(tableName);
    }

    /**
     * Validates a column name.
     *
     * @param columnName the column name to validate
     * @return true if valid, false otherwise
     */
    private boolean validateColumnName(String columnName) {
        return isValidIdentifier(columnName);
    }

    /**
     * Parses column definitions from tokens.
     *
     * @param tokens     the tokenized query
     * @param startIndex the starting index for column definitions
     * @return list of parsed column definitions
     */
    private List<ColumnDefinition> parseColumnDefinitions(List<String> tokens, int startIndex) {
        List<ColumnDefinition> columns = new ArrayList<>();

        // Simplified parsing - would need more sophisticated implementation
        for (int i = startIndex + 1; i < tokens.size(); i++) {
            String token = tokens.get(i);

            if (token.equals(")")) {
                break;
            }

            if (!token.equals("(") && !token.equals(",") && validateColumnName(token)) {
                // Look for data type in next token
                if (i + 1 < tokens.size()) {
                    String dataType = tokens.get(i + 1);
                    if (isValidDataType(dataType)) {
                        ColumnDefinition column = new ColumnDefinition(token, normalizeDataType(dataType));
                        columns.add(column);
                        i++; // Skip the data type token
                    }
                }
            }
        }

        return columns;
    }

    // Helper classes for simple queries

    /**
     * Simple implementation for basic queries that don't need complex parsing.
     */
    private static class SimpleQuery extends ParsedQuery {
        public SimpleQuery(QueryType queryType, String originalQuery) {
            super(queryType, originalQuery);
            this.isValid = true;
        }

        @Override
        public boolean validate() {
            return true;
        }

        @Override
        public String toString() {
            return "SimpleQuery{type=" + queryType + ", query='" + originalQuery + "'}";
        }
    }

    /**
     * Implementation for invalid queries.
     */
    private static class InvalidQuery extends ParsedQuery {
        public InvalidQuery(String errorMessage) {
            super(QueryType.UNKNOWN, "");
            setError(errorMessage);
        }

        @Override
        public boolean validate() {
            return false;
        }

        @Override
        public String toString() {
            return "InvalidQuery{error='" + getErrorMessage() + "'}";
        }
    }
}