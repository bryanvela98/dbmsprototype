package com.dbms.query;

import java.util.*;

/**
 * Query result class representing the outcome of query execution.
 * Provides standardized result handling for all SQL operations.
 * Author: Bryan Vela
 */
public class QueryResult {

    private boolean success;
    private String message;
    private List<Map<String, Object>> resultData;
    private List<String> columnNames;
    private int affectedRows;
    private long executionTimeMs;

    // Constructors

    /**
     * Constructor
     *
     * @param success whether the query was successful
     * @param message result message
     */
    public QueryResult(boolean success, String message) {
        this.success = success;
        this.message = message;
        this.resultData = new ArrayList<>();
        this.columnNames = new ArrayList<>();
        this.affectedRows = 0;
        this.executionTimeMs = 0;
    }

    /**
     * Constructor for QueryResult with data.
     *
     * @param success whether the query was successful
     * @param message result message
     * @param data    result data
     */
    public QueryResult(boolean success, String message, List<Map<String, Object>> data) {
        this(success, message);
        this.resultData = data != null ? data : new ArrayList<>();
    }

    // SUCCESS FACTORY METHODS

    /**
     * Creates a successful result with message.
     *
     * @param message success message
     * @return successful QueryResult
     */
    public static QueryResult success(String message) {
        return new QueryResult(true, message);
    }

    /**
     * Creates a successful result with data.
     *
     * @param data    result data
     * @param columns column names
     * @return successful QueryResult with data
     */
    public static QueryResult successWithData(List<Map<String, Object>> data, List<String> columns) {
        QueryResult result = new QueryResult(true, "Query executed successfully", data);
        result.columnNames = columns != null ? new ArrayList<>(columns) : new ArrayList<>();
        return result;
    }

    /**
     * Creates a successful result with affected row count.
     *
     * @param affectedRows number of rows affected
     * @return successful QueryResult with row count
     */
    public static QueryResult successWithRowCount(int affectedRows) {
        QueryResult result = new QueryResult(true, affectedRows + " row(s) affected");
        result.affectedRows = affectedRows;
        return result;
    }

    // ERROR FACTORY METHODS

    /**
     * Creates an error result with message.
     *
     * @param message error message
     * @return error QueryResult
     */
    public static QueryResult error(String message) {
        return new QueryResult(false, message);
    }

    /**
     * Creates an error result with message and exception.
     *
     * @param message error message
     * @param e       exception that caused the error
     * @return error QueryResult
     */
    public static QueryResult error(String message, Exception e) {
        String fullMessage = message;
        if (e != null && e.getMessage() != null) {
            fullMessage += ": " + e.getMessage();
        }
        return new QueryResult(false, fullMessage);
    }

    // Getters and setters

    /**
     * Checks if the query was successful.
     *
     * @return true if successful, false otherwise
     */
    public boolean isSuccess() {
        return success;
    }

    /**
     * Gets the result message.
     *
     * @return the result message
     */
    public String getMessage() {
        return message;
    }

    /**
     * Gets the result data.
     *
     * @return list of result rows
     */
    public List<Map<String, Object>> getResultData() {
        return resultData != null ? new ArrayList<>(resultData) : new ArrayList<>();
    }

    /**
     * Gets the column names.
     *
     * @return list of column names
     */
    public List<String> getColumnNames() {
        return columnNames != null ? new ArrayList<>(columnNames) : new ArrayList<>();
    }

    /**
     * Gets the number of affected rows.
     *
     * @return number of affected rows
     */
    public int getAffectedRows() {
        return affectedRows;
    }

    /**
     * Gets the execution time in milliseconds.
     *
     * @return execution time in milliseconds
     */
    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    /**
     * Sets the execution time.
     *
     * @param executionTimeMs execution time in milliseconds
     */
    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    /**
     * Sets the affected rows count.
     *
     * @param affectedRows number of affected rows
     */
    public void setAffectedRows(int affectedRows) {
        this.affectedRows = affectedRows;
    }

    /**
     * Sets the column names.
     *
     * @param columnNames list of column names
     */
    public void setColumnNames(List<String> columnNames) {
        this.columnNames = columnNames != null ? new ArrayList<>(columnNames) : new ArrayList<>();
    }

    /**
     * Sets the result data.
     *
     * @param resultData list of result rows
     */
    public void setResultData(List<Map<String, Object>> resultData) {
        this.resultData = resultData != null ? new ArrayList<>(resultData) : new ArrayList<>();
    }

    // Utility methods

    /**
     * Checks if the result contains data.
     *
     * @return true if result has data, false otherwise
     */
    public boolean hasData() {
        return resultData != null && !resultData.isEmpty();
    }

    /**
     * Gets the number of rows in the result.
     *
     * @return number of rows in the result
     */
    public int getRowCount() {
        return resultData != null ? resultData.size() : 0;
    }

    /**
     * Gets a formatted string representation of the result.
     *
     * @return formatted result string
     */
    public String getFormattedResult() {
        StringBuilder sb = new StringBuilder();

        if (!success) {
            sb.append("ERROR: ").append(message);
            return sb.toString();
        }

        sb.append(message);

        if (hasData()) {
            sb.append("\n\n");

            // Print column headers
            if (columnNames != null && !columnNames.isEmpty()) {
                for (int i = 0; i < columnNames.size(); i++) {
                    sb.append(String.format("%-20s", columnNames.get(i)));
                    if (i < columnNames.size() - 1) {
                        sb.append(" | ");
                    }
                }
                sb.append("\n");

                // Print separator line
                for (int i = 0; i < columnNames.size(); i++) {
                    sb.append("--------------------");
                    if (i < columnNames.size() - 1) {
                        sb.append("-+-");
                    }
                }
                sb.append("\n");

                // Print data rows
                for (Map<String, Object> row : resultData) {
                    for (int i = 0; i < columnNames.size(); i++) {
                        String columnName = columnNames.get(i);
                        Object value = row.get(columnName);
                        String displayValue = value != null ? value.toString() : "NULL";
                        sb.append(String.format("%-20s", displayValue));
                        if (i < columnNames.size() - 1) {
                            sb.append(" | ");
                        }
                    }
                    sb.append("\n");
                }
            } else {
                // If no column names, just display raw data
                for (Map<String, Object> row : resultData) {
                    sb.append(row.toString()).append("\n");
                }
            }

            sb.append("\n").append(getRowCount()).append(" row(s) in set");
        } else if (affectedRows > 0) {
            sb.append("\n").append(affectedRows).append(" row(s) affected");
        }

        if (executionTimeMs > 0) {
            sb.append(" (").append(executionTimeMs).append(" ms)");
        }

        return sb.toString();
    }

    /**
     * Prints the result to console.
     */
    public void printResult() {
        System.out.println(getFormattedResult());
    }

    /**
     * Returns a string representation of the QueryResult.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "QueryResult{" +
                "success=" + success +
                ", message='" + message + '\'' +
                ", rowCount=" + getRowCount() +
                ", affectedRows=" + affectedRows +
                ", executionTimeMs=" + executionTimeMs +
                '}';
    }

    /**
     * Checks if this result is equal to another object.
     *
     * @param obj the object to compare with
     * @return true if equal, false otherwise
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        QueryResult that = (QueryResult) obj;

        return success == that.success &&
                affectedRows == that.affectedRows &&
                executionTimeMs == that.executionTimeMs &&
                Objects.equals(message, that.message) &&
                Objects.equals(resultData, that.resultData) &&
                Objects.equals(columnNames, that.columnNames);
    }

    /**
     * Generates a hash code for this QueryResult.
     *
     * @return hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(success, message, resultData, columnNames, affectedRows, executionTimeMs);
    }
}