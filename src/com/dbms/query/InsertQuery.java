package com.dbms.query;

import java.util.*;

/**
 * Parsed representation of an INSERT query.
 * Handles parsing and validation of data insertion statements.
 * Author: Bryan Vela
 */
public class InsertQuery extends ParsedQuery {

    private String tableName;
    private List<String> columns;
    private List<Object> values;

    /**
     * Constructor for InsertQuery.
     *
     * @param originalQuery the original INSERT query string
     */
    public InsertQuery(String originalQuery) {
        super(QueryType.INSERT, originalQuery);
        this.columns = new ArrayList<>();
        this.values = new ArrayList<>();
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
     * Gets the column names.
     *
     * @return the list of column names
     */
    public List<String> getColumns() {
        return new ArrayList<>(columns);
    }

    /**
     * Gets the values to insert.
     *
     * @return the list of values
     */
    public List<Object> getValues() {
        return new ArrayList<>(values);
    }

    /**
     * Validates the INSERT query.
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

        // Check if values exist
        if (values.isEmpty()) {
            setError("At least one value is required");
            return false;
        }

        // Check if columns and values match in count (when columns are specified)
        if (!columns.isEmpty() && columns.size() != values.size()) {
            setError("Number of columns (" + columns.size() +
                    ") does not match number of values (" + values.size() + ")");
            return false;
        }

        // Validate column names
        for (String column : columns) {
            if (!isValidIdentifier(column)) {
                setError("Invalid column name: " + column);
                return false;
            }
        }

        // Check for duplicate columns
        Set<String> uniqueColumns = new HashSet<>();
        for (String column : columns) {
            if (uniqueColumns.contains(column.toLowerCase())) {
                setError("Duplicate column name: " + column);
                return false;
            }
            uniqueColumns.add(column.toLowerCase());
        }

        this.isValid = true;
        return true;
    }

    /**
     * Parses the original query to extract table name, columns, and values.
     */
    private void parseQuery() {
        try {
            String query = originalQuery.trim();

            // Remove INSERT INTO keywords (case insensitive)
            if (!query.toLowerCase().startsWith("insert into")) {
                setError("Query must start with INSERT INTO");
                return;
            }

            query = query.substring(11).trim(); // Remove "INSERT INTO"

            // Find VALUES keyword
            int valuesIndex = findKeywordIndex(query, "values");
            if (valuesIndex == -1) {
                setError("Missing VALUES clause");
                return;
            }

            // Extract table name and optional column list
            String tableAndColumns = query.substring(0, valuesIndex).trim();
            parseTableAndColumns(tableAndColumns);

            // Extract values
            String valuesStr = query.substring(valuesIndex + 6).trim(); // Remove "VALUES"
            parseValues(valuesStr);

        } catch (Exception e) {
            setError("Error parsing query: " + e.getMessage());
        }
    }

    /**
     * Parses the table name and optional column list.
     *
     * @param tableAndColumns the table and columns string
     */
    private void parseTableAndColumns(String tableAndColumns) {
        int openParen = tableAndColumns.indexOf('(');

        if (openParen == -1) {
            // No column list specified
            this.tableName = tableAndColumns.trim();
        } else {
            // Column list specified
            this.tableName = tableAndColumns.substring(0, openParen).trim();

            int closeParen = tableAndColumns.lastIndexOf(')');
            if (closeParen == -1) {
                setError("Missing closing parenthesis for column list");
                return;
            }

            String columnsStr = tableAndColumns.substring(openParen + 1, closeParen).trim();
            parseColumns(columnsStr);
        }
    }

    /**
     * Parses the column names.
     *
     * @param columnsStr the columns string
     */
    private void parseColumns(String columnsStr) {
        if (!columnsStr.trim().isEmpty()) {
            String[] columnArray = columnsStr.split(",");
            for (String column : columnArray) {
                String trimmed = column.trim();
                if (!trimmed.isEmpty()) {
                    columns.add(trimmed);
                }
            }
        }
    }

    /**
     * Parses the values to insert.
     *
     * @param valuesStr the values string
     */
    private void parseValues(String valuesStr) {
        valuesStr = valuesStr.trim();

        if (!valuesStr.startsWith("(") || !valuesStr.endsWith(")")) {
            setError("Values must be enclosed in parentheses");
            return;
        }

        String valuesList = valuesStr.substring(1, valuesStr.length() - 1).trim();

        if (valuesList.isEmpty()) {
            setError("Values list cannot be empty");
            return;
        }

        // Parse individual values
        List<String> valueStrings = parseValuesList(valuesList);

        for (String valueStr : valueStrings) {
            Object value = parseValue(valueStr.trim());
            values.add(value);
        }
    }

    /**
     * Parses a comma-separated list of values, respecting quoted strings.
     *
     * @param valuesList the values list string
     * @return list of individual value strings
     */
    private List<String> parseValuesList(String valuesList) {
        List<String> result = new ArrayList<>();
        StringBuilder currentValue = new StringBuilder();
        boolean inQuotes = false;
        char quoteChar = 0;

        for (int i = 0; i < valuesList.length(); i++) {
            char c = valuesList.charAt(i);

            if (!inQuotes && (c == '\'' || c == '"')) {
                inQuotes = true;
                quoteChar = c;
                currentValue.append(c);
            } else if (inQuotes && c == quoteChar) {
                inQuotes = false;
                currentValue.append(c);
            } else if (!inQuotes && c == ',') {
                result.add(currentValue.toString());
                currentValue = new StringBuilder();
            } else {
                currentValue.append(c);
            }
        }

        if (currentValue.length() > 0) {
            result.add(currentValue.toString());
        }

        return result;
    }

    /**
     * Parses a single value string into an appropriate object type.
     *
     * @param valueStr the value string
     * @return the parsed value object
     */
    private Object parseValue(String valueStr) {
        valueStr = valueStr.trim();

        if (valueStr.equalsIgnoreCase("null")) {
            return null;
        }

        // Check for quoted strings
        if ((valueStr.startsWith("'") && valueStr.endsWith("'")) ||
                (valueStr.startsWith("\"") && valueStr.endsWith("\""))) {
            return valueStr.substring(1, valueStr.length() - 1);
        }

        // Try to parse as number
        try {
            if (valueStr.contains(".")) {
                return Double.parseDouble(valueStr);
            } else {
                return Integer.parseInt(valueStr);
            }
        } catch (NumberFormatException e) {
            // Not a number, treat as string
            return valueStr;
        }
    }

    /**
     * Finds the index of a keyword in a case-insensitive manner.
     *
     * @param query   the query string
     * @param keyword the keyword to find
     * @return the index of the keyword, or -1 if not found
     */
    private int findKeywordIndex(String query, String keyword) {
        String lowerQuery = query.toLowerCase();
        String lowerKeyword = keyword.toLowerCase();

        int index = 0;
        while (index < lowerQuery.length()) {
            int found = lowerQuery.indexOf(lowerKeyword, index);
            if (found == -1) {
                return -1;
            }

            // Check if it's a whole word (not part of another word)
            boolean isWholeWord = true;

            // Check character before
            if (found > 0 && Character.isLetterOrDigit(lowerQuery.charAt(found - 1))) {
                isWholeWord = false;
            }

            // Check character after
            int endIndex = found + lowerKeyword.length();
            if (endIndex < lowerQuery.length() && Character.isLetterOrDigit(lowerQuery.charAt(endIndex))) {
                isWholeWord = false;
            }

            if (isWholeWord) {
                return found;
            }

            index = found + 1;
        }

        return -1;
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

    @Override
    public String toString() {
        return "InsertQuery{" +
                "tableName='" + tableName + '\'' +
                ", columns=" + columns +
                ", values=" + values +
                ", isValid=" + isValid +
                '}';
    }
}
