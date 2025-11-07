package com.dbms.query;

import java.util.*;

/**
 * Parsed representation of an UPDATE query.
 * Handles parsing and validation of data update statements.
 * Author: Bryan Vela
 */
public class UpdateQuery extends ParsedQuery {

    private String tableName;
    private Map<String, Object> setClause;
    private String whereClause;

    /**
     * Constructor for UpdateQuery.
     *
     * @param originalQuery the original UPDATE query string
     */
    public UpdateQuery(String originalQuery) {
        super(QueryType.UPDATE, originalQuery);
        this.setClause = new HashMap<>();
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
     * Gets the SET clause as a map of column-value pairs.
     *
     * @return the SET clause map
     */
    public Map<String, Object> getSetClause() {
        return new HashMap<>(setClause);
    }

    /**
     * Gets the WHERE clause.
     *
     * @return the WHERE clause, or null if none
     */
    public String getWhereClause() {
        return whereClause;
    }

    /**
     * Validates the UPDATE query.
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

        // Check if SET clause exists
        if (setClause.isEmpty()) {
            setError("SET clause is required");
            return false;
        }

        // Validate column names in SET clause
        for (String column : setClause.keySet()) {
            if (!isValidIdentifier(column)) {
                setError("Invalid column name: " + column);
                return false;
            }
        }

        this.isValid = true;
        return true;
    }

    /**
     * Parses the original query to extract table name, SET clause, and WHERE
     * clause.
     */
    private void parseQuery() {
        try {
            String query = originalQuery.trim();

            // Remove UPDATE keyword (case insensitive)
            if (!query.toLowerCase().startsWith("update")) {
                setError("Query must start with UPDATE");
                return;
            }

            query = query.substring(6).trim(); // Remove "UPDATE"

            // Find SET keyword
            int setIndex = findKeywordIndex(query, "set");
            if (setIndex == -1) {
                setError("Missing SET clause");
                return;
            }

            // Extract table name
            this.tableName = query.substring(0, setIndex).trim();

            // Find WHERE keyword
            int whereIndex = findKeywordIndex(query, "where");

            // Extract SET clause
            int setEnd = whereIndex != -1 ? whereIndex : query.length();
            String setStr = query.substring(setIndex + 3, setEnd).trim(); // Remove "SET"
            parseSetClause(setStr);

            // Extract WHERE clause
            if (whereIndex != -1) {
                this.whereClause = query.substring(whereIndex + 5).trim(); // Remove "WHERE"
            }

        } catch (Exception e) {
            setError("Error parsing query: " + e.getMessage());
        }
    }

    /**
     * Parses the SET clause to extract column-value assignments.
     *
     * @param setStr the SET clause string
     */
    private void parseSetClause(String setStr) {
        String[] assignments = setStr.split(",");

        for (String assignment : assignments) {
            assignment = assignment.trim();
            int equalsIndex = assignment.indexOf('=');

            if (equalsIndex == -1) {
                setError("Invalid assignment in SET clause: " + assignment);
                return;
            }

            String columnName = assignment.substring(0, equalsIndex).trim();
            String valueStr = assignment.substring(equalsIndex + 1).trim();

            Object value = parseValue(valueStr);
            setClause.put(columnName, value);
        }
    }

    /**
     * Parses a value string into an appropriate object type.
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
                return Double.valueOf(valueStr);
            } else {
                return Integer.valueOf(valueStr);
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
        return "UpdateQuery{" +
                "tableName='" + tableName + '\'' +
                ", setClause=" + setClause +
                ", whereClause='" + whereClause + '\'' +
                ", isValid=" + isValid +
                '}';
    }
}
