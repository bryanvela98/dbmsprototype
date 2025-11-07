package com.dbms.query;

/**
 * Abstract base class for parsed SQL queries in the DBMS.
 * Provides common functionality for query validation and error handling.
 * Author: Bryan Vela
 */
public abstract class ParsedQuery {

    protected QueryType queryType;
    protected String originalQuery;
    protected boolean isValid;
    protected String errorMessage;

    // Constructor

    /**
     * Constructor for ParsedQuery.
     *
     * @param queryType     the type of query
     * @param originalQuery the original query string
     */
    public ParsedQuery(QueryType queryType, String originalQuery) {
        this.queryType = queryType;
        this.originalQuery = originalQuery;
        this.isValid = false;
        this.errorMessage = null;
    }

    // Common methods

    /**
     * Gets the query type.
     *
     * @return the query type
     */
    public QueryType getQueryType() {
        return queryType;
    }

    /**
     * Gets the original query string.
     *
     * @return the original query string
     */
    public String getOriginalQuery() {
        return originalQuery;
    }

    /**
     * Checks if the query is valid.
     *
     * @return true if valid, false otherwise
     */
    public boolean isValid() {
        return isValid;
    }

    /**
     * Gets the error message if query is invalid.
     *
     * @return the error message, or null if no error
     */
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * Sets an error message and marks the query as invalid.
     *
     * @param message the error message
     */
    public void setError(String message) {
        this.errorMessage = message;
        this.isValid = false;
    }

    // Abstract methods for validation

    /**
     * Validates the parsed query.
     * Subclasses must implement this to perform specific validation logic.
     *
     * @return true if validation passes, false otherwise
     */
    public abstract boolean validate();

    /**
     * Returns a string representation of the parsed query.
     * Subclasses must implement this to provide meaningful output.
     *
     * @return string representation of the query
     */
    @Override
    public abstract String toString();
}
