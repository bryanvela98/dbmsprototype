package com.dbms.query;

import java.util.*;

/**
 * Parsed representation of a SELECT query.
 * Handles parsing and validation of data selection statements.
 * Author: Bryan Vela
 */
public class SelectQuery extends ParsedQuery {

    private List<String> selectedColumns;
    private String tableName;
    private String whereClause;
    private String orderByColumn;
    private boolean isAscending;

    /**
     * Constructor for SelectQuery.
     *
     * @param originalQuery the original SELECT query string
     */
    public SelectQuery(String originalQuery) {
        super(QueryType.SELECT, originalQuery);
        this.selectedColumns = new ArrayList<>();
        this.isAscending = true; // Default to ascending
        parseQuery();
    }

    /**
     * Gets the selected columns.
     *
     * @return the list of selected column names
     */
    public List<String> getSelectedColumns() {
        return new ArrayList<>(selectedColumns);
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
     * Gets the ORDER BY column.
     *
     * @return the ORDER BY column, or null if none
     */
    public String getOrderByColumn() {
        return orderByColumn;
    }

    /**
     * Checks if ORDER BY is ascending.
     *
     * @return true if ascending, false if descending
     */
    public boolean isAscending() {
        return isAscending;
    }

    /**
     * Validates the SELECT query.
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

        // Check if columns are selected
        if (selectedColumns.isEmpty()) {
            setError("At least one column must be selected");
            return false;
        }

        // Validate selected columns
        for (String column : selectedColumns) {
            if (!column.equals("*") && !isValidIdentifier(column)) {
                setError("Invalid column name: " + column);
                return false;
            }
        }

        // Validate ORDER BY column if specified
        if (orderByColumn != null && !isValidIdentifier(orderByColumn)) {
            setError("Invalid ORDER BY column: " + orderByColumn);
            return false;
        }

        this.isValid = true;
        return true;
    }

    /**
     * Parses the original query to extract columns, table, WHERE, and ORDER BY
     * clauses.
     */
    private void parseQuery() {
        try {
            String query = originalQuery.trim();

            // Remove SELECT keyword (case insensitive)
            if (!query.toLowerCase().startsWith("select")) {
                setError("Query must start with SELECT");
                return;
            }

            query = query.substring(6).trim(); // Remove "SELECT"

            // Find FROM keyword
            int fromIndex = findKeywordIndex(query, "from");
            if (fromIndex == -1) {
                setError("Missing FROM clause");
                return;
            }

            // Extract selected columns
            String columnsStr = query.substring(0, fromIndex).trim();
            parseSelectedColumns(columnsStr);

            // Extract remaining part after FROM
            String remaining = query.substring(fromIndex + 4).trim(); // Remove "FROM"

            // Find WHERE and ORDER BY keywords
            int whereIndex = findKeywordIndex(remaining, "where");
            int orderByIndex = findKeywordIndex(remaining, "order by");

            // Extract table name
            int tableNameEnd = remaining.length();
            if (whereIndex != -1) {
                tableNameEnd = Math.min(tableNameEnd, whereIndex);
            }
            if (orderByIndex != -1) {
                tableNameEnd = Math.min(tableNameEnd, orderByIndex);
            }

            this.tableName = remaining.substring(0, tableNameEnd).trim();

            // Extract WHERE clause
            if (whereIndex != -1) {
                int whereEnd = remaining.length();
                if (orderByIndex != -1 && orderByIndex > whereIndex) {
                    whereEnd = orderByIndex;
                }
                this.whereClause = remaining.substring(whereIndex + 5, whereEnd).trim(); // Remove "WHERE"
            }

            // Extract ORDER BY clause
            if (orderByIndex != -1) {
                String orderByStr = remaining.substring(orderByIndex + 8).trim(); // Remove "ORDER BY"
                parseOrderBy(orderByStr);
            }

        } catch (Exception e) {
            setError("Error parsing query: " + e.getMessage());
        }
    }

    /**
     * Parses the selected columns string.
     *
     * @param columnsStr the columns string
     */
    private void parseSelectedColumns(String columnsStr) {
        if (columnsStr.trim().equals("*")) {
            selectedColumns.add("*");
        } else {
            String[] columns = columnsStr.split(",");
            for (String column : columns) {
                String trimmed = column.trim();
                if (!trimmed.isEmpty()) {
                    selectedColumns.add(trimmed);
                }
            }
        }
    }

    /**
     * Parses the ORDER BY clause.
     *
     * @param orderByStr the ORDER BY string
     */
    private void parseOrderBy(String orderByStr) {
        String[] parts = orderByStr.trim().split("\\s+");
        if (parts.length > 0) {
            this.orderByColumn = parts[0];

            if (parts.length > 1) {
                String direction = parts[1].toLowerCase();
                this.isAscending = !direction.equals("desc");
            }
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
        return "SelectQuery{" +
                "selectedColumns=" + selectedColumns +
                ", tableName='" + tableName + '\'' +
                ", whereClause='" + whereClause + '\'' +
                ", orderByColumn='" + orderByColumn + '\'' +
                ", isAscending=" + isAscending +
                ", isValid=" + isValid +
                '}';
    }
}
