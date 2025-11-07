package com.dbms.query;

/**
 * Parsed representation of a DELETE query.
 * Handles parsing and validation of data deletion statements.
 * Author: Bryan Vela
 */
public class DeleteQuery extends ParsedQuery {

    private String tableName;
    private String whereClause;

    /**
     * Constructor for DeleteQuery.
     *
     * @param originalQuery the original DELETE query string
     */
    public DeleteQuery(String originalQuery) {
        super(QueryType.DELETE, originalQuery);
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
     * Gets the WHERE clause.
     *
     * @return the WHERE clause, or null if none
     */
    public String getWhereClause() {
        return whereClause;
    }

    /**
     * Validates the DELETE query.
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

        this.isValid = true;
        return true;
    }

    /**
     * Parses the original query to extract table name and WHERE clause.
     */
    private void parseQuery() {
        try {
            String query = originalQuery.trim();

            // Remove DELETE FROM keywords (case insensitive)
            if (!query.toLowerCase().startsWith("delete from")) {
                setError("Query must start with DELETE FROM");
                return;
            }

            query = query.substring(11).trim(); // Remove "DELETE FROM"

            // Find WHERE keyword
            int whereIndex = findKeywordIndex(query, "where");

            if (whereIndex == -1) {
                // No WHERE clause
                this.tableName = query.trim();
            } else {
                // Extract table name
                this.tableName = query.substring(0, whereIndex).trim();

                // Extract WHERE clause
                this.whereClause = query.substring(whereIndex + 5).trim(); // Remove "WHERE"
            }

        } catch (Exception e) {
            setError("Error parsing query: " + e.getMessage());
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
        return "DeleteQuery{" +
                "tableName='" + tableName + '\'' +
                ", whereClause='" + whereClause + '\'' +
                ", isValid=" + isValid +
                '}';
    }
}
