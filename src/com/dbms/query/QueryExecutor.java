package com.dbms.query;

import com.dbms.model.Column;
import com.dbms.model.Database;
import com.dbms.model.Table;
import com.dbms.storage.IStorageProvider;
import java.util.*;

/**
 * Query executor for executing parsed SQL queries in the DBMS.
 * Handles all query types and returns standardized results.
 * Author: Bryan Vela
 */
public class QueryExecutor {

    private IStorageProvider storageProvider;
    private String currentDatabase;

    /**
     * Constructor
     *
     * @param storageProvider the storage provider for data persistence
     */
    public QueryExecutor(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.currentDatabase = null;
    }

    /**
     * Executes a parsed query and returns the result.
     *
     * @param parsedQuery the parsed query to execute
     * @return the query result
     */
    public QueryResult executeQuery(ParsedQuery parsedQuery) {
        if (parsedQuery == null) {
            return QueryResult.error("Null query provided");
        }

        if (!parsedQuery.validate()) {
            return QueryResult.error("Query validation failed: " + parsedQuery.getErrorMessage());
        }

        long startTime = System.currentTimeMillis();
        QueryResult result;

        try {
            switch (parsedQuery.getQueryType()) {
                case CREATE_TABLE:
                    result = executeCreateTable((CreateTableQuery) parsedQuery);
                    break;
                case SELECT:
                    result = executeSelect((SelectQuery) parsedQuery);
                    break;
                case INSERT:
                    result = executeInsert((InsertQuery) parsedQuery);
                    break;
                case UPDATE:
                    result = executeUpdate((UpdateQuery) parsedQuery);
                    break;
                case DELETE:
                    result = executeDelete((DeleteQuery) parsedQuery);
                    break;
                case CREATE_DATABASE:
                    result = executeCreateDatabase(parsedQuery);
                    break;
                case USE_DATABASE:
                    result = executeUseDatabase(parsedQuery);
                    break;
                case SHOW_DATABASES:
                    result = executeShowDatabases(parsedQuery);
                    break;
                case DESCRIBE_TABLE:
                    result = executeDescribeTable(parsedQuery);
                    break;
                default:
                    result = QueryResult.error("Unsupported query type: " + parsedQuery.getQueryType());
            }
        } catch (Exception e) {
            result = QueryResult.error("Execution error", e);
        }

        long executionTime = System.currentTimeMillis() - startTime;
        result.setExecutionTimeMs(executionTime);

        return result;
    }

    /**
     * Executes CREATE TABLE query.
     */
    private QueryResult executeCreateTable(CreateTableQuery query) {
        if (currentDatabase == null) {
            return QueryResult.error("No database selected. Use 'USE database_name' first.");
        }

        try {
            String tableName = query.getTableName();
            var columnDefs = query.getColumns();

            // Convert ColumnDefinitions to Columns
            List<Column> columns = new ArrayList<>();
            for (var colDef : columnDefs) {
                Column column = new Column();
                column.setColumnName(colDef.getName());
                column.setDataType(colDef.getDataType());
                column.setPrimaryKey(colDef.isPrimaryKey());
                column.setNotNull(colDef.isNotNull());
                column.setDefaultValue(null); // CreateTableQuery.ColumnDefinition doesn't have getDefaultValue()
                if (colDef.getMaxLength() > 0) {
                    column.setMaxLength(colDef.getMaxLength());
                }
                columns.add(column);
            }

            // Create and save table
            Table table = new Table(tableName);
            for (Column column : columns) {
                table.addColumn(column);
            }
            String tableKey = currentDatabase + "_" + tableName;
            boolean saved = storageProvider.save(tableKey, table);

            if (saved) {
                return QueryResult.success("Table '" + tableName + "' created successfully.");
            } else {
                return QueryResult.error("Failed to create table '" + tableName + "'");
            }

        } catch (Exception e) {
            return QueryResult.error("Error creating table", e);
        }
    }

    /**
     * Executes SELECT query.
     */
    private QueryResult executeSelect(SelectQuery query) {
        if (currentDatabase == null) {
            return QueryResult.error("No database selected. Use 'USE database_name' first.");
        }

        try {
            String tableName = query.getTableName();
            String tableKey = currentDatabase + "_" + tableName;

            // Load table
            Table table = storageProvider.load(tableKey, Table.class);
            if (table == null) {
                return QueryResult.error("Table '" + tableName + "' not found");
            }

            // Load table data
            List<Map<String, Object>> tableData = loadTableData(tableKey);

            // Apply WHERE clause if present
            if (query.getWhereClause() != null) {
                tableData = applyWhereClause(tableData, query.getWhereClause());
            }

            // Select specific columns
            List<String> selectedColumns = query.getSelectedColumns();
            if (selectedColumns.contains("*")) {
                selectedColumns = table.getColumnNames();
            }

            // Project columns
            List<Map<String, Object>> resultData = projectColumns(tableData, selectedColumns);

            return QueryResult.successWithData(resultData, selectedColumns);

        } catch (Exception e) {
            return QueryResult.error("Error executing SELECT", e);
        }
    }

    /**
     * Executes INSERT query.
     */
    private QueryResult executeInsert(InsertQuery query) {
        if (currentDatabase == null) {
            return QueryResult.error("No database selected. Use 'USE database_name' first.");
        }

        try {
            String tableName = query.getTableName();
            String tableKey = currentDatabase + "_" + tableName;

            // Load table schema
            Table table = storageProvider.load(tableKey, Table.class);
            if (table == null) {
                return QueryResult.error("Table '" + tableName + "' not found");
            }

            // Validate and insert data
            Map<String, Object> newRow = new HashMap<>();
            List<String> columnNames = query.getColumns();
            List<Object> values = query.getValues();

            // If no column names specified, use all columns in order
            if (columnNames.isEmpty()) {
                columnNames = table.getColumnNames();
            }

            if (columnNames.size() != values.size()) {
                return QueryResult.error("Column count doesn't match value count");
            }

            // Validate and convert values
            for (int i = 0; i < columnNames.size(); i++) {
                String columnName = columnNames.get(i);
                Object value = values.get(i);

                Column column = table.getColumn(columnName);
                if (column == null) {
                    return QueryResult.error("Column '" + columnName + "' not found");
                }

                // Validate value
                if (!column.validateValue(value)) {
                    return QueryResult.error("Invalid value for column '" + columnName + "'");
                }

                newRow.put(columnName, column.convertValue(value.toString()));
            }

            // Save the new row
            String rowKey = tableKey + "_row_" + System.currentTimeMillis();
            boolean saved = storageProvider.save(rowKey, newRow);

            if (saved) {
                return QueryResult.successWithRowCount(1);
            } else {
                return QueryResult.error("Failed to insert row");
            }

        } catch (Exception e) {
            return QueryResult.error("Error executing INSERT", e);
        }
    }

    /**
     * Executes UPDATE query.
     */
    private QueryResult executeUpdate(UpdateQuery query) {
        // Placeholder implementation
        return QueryResult.error("UPDATE not yet implemented");
    }

    /**
     * Executes DELETE query.
     */
    private QueryResult executeDelete(DeleteQuery query) {
        // Placeholder implementation
        return QueryResult.error("DELETE not yet implemented");
    }

    /**
     * Executes CREATE DATABASE query.
     */
    private QueryResult executeCreateDatabase(ParsedQuery query) {
        try {
            // Extract database name from query
            String[] tokens = query.getOriginalQuery().split("\\s+");
            if (tokens.length < 3) {
                return QueryResult.error("Invalid CREATE DATABASE syntax");
            }

            String dbName = tokens[2];
            Database database = new Database(dbName);

            boolean saved = storageProvider.save("db_" + dbName, database);

            if (saved) {
                return QueryResult.success("Database '" + dbName + "' created successfully.");
            } else {
                return QueryResult.error("Failed to create database '" + dbName + "'");
            }

        } catch (Exception e) {
            return QueryResult.error("Error creating database", e);
        }
    }

    /**
     * Executes USE DATABASE query.
     */
    private QueryResult executeUseDatabase(ParsedQuery query) {
        try {
            String[] tokens = query.getOriginalQuery().split("\\s+");
            if (tokens.length < 2) {
                return QueryResult.error("Invalid USE syntax");
            }

            String dbName = tokens[1];
            Database database = storageProvider.load("db_" + dbName, Database.class);

            if (database != null) {
                this.currentDatabase = dbName;
                return QueryResult.success("Database changed to '" + dbName + "'");
            } else {
                return QueryResult.error("Database '" + dbName + "' not found");
            }

        } catch (Exception e) {
            return QueryResult.error("Error using database", e);
        }
    }

    /**
     * Executes SHOW DATABASES query.
     */
    private QueryResult executeShowDatabases(ParsedQuery query) {
        try {
            List<Database> databases = storageProvider.loadAll("db_*", Database.class);
            List<Map<String, Object>> resultData = new ArrayList<>();

            for (Database db : databases) {
                Map<String, Object> row = new HashMap<>();
                row.put("Database", db.getDatabaseName());
                resultData.add(row);
            }

            return QueryResult.successWithData(resultData, Arrays.asList("Database"));

        } catch (Exception e) {
            return QueryResult.error("Error showing databases", e);
        }
    }

    /**
     * Executes DESCRIBE TABLE query.
     */
    private QueryResult executeDescribeTable(ParsedQuery query) {
        if (currentDatabase == null) {
            return QueryResult.error("No database selected. Use 'USE database_name' first.");
        }

        try {
            String[] tokens = query.getOriginalQuery().split("\\s+");
            if (tokens.length < 2) {
                return QueryResult.error("Invalid DESCRIBE syntax");
            }

            String tableName = tokens[1];
            String tableKey = currentDatabase + "_" + tableName;

            Table table = storageProvider.load(tableKey, Table.class);
            if (table == null) {
                return QueryResult.error("Table '" + tableName + "' not found");
            }

            List<Map<String, Object>> resultData = new ArrayList<>();
            for (Column column : table.getColumns()) {
                Map<String, Object> row = new HashMap<>();
                row.put("Field", column.getColumnName());
                row.put("Type", column.getDataType());
                row.put("Null", column.isNotNull() ? "NO" : "YES");
                row.put("Key", column.isPrimaryKey() ? "PRI" : "");
                row.put("Default", column.getDefaultValue());
                resultData.add(row);
            }

            return QueryResult.successWithData(resultData,
                    Arrays.asList("Field", "Type", "Null", "Key", "Default"));

        } catch (Exception e) {
            return QueryResult.error("Error describing table", e);
        }
    }

    // HELPER METHODS

    /**
     * Loads all data for a table.
     */
    private List<Map<String, Object>> loadTableData(String tableKey) {
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> data = (List<Map<String, Object>>) (List<?>) storageProvider
                    .loadAll(tableKey + "_row_*", Map.class);
            return data;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * Applies WHERE clause filtering (simplified implementation).
     */
    private List<Map<String, Object>> applyWhereClause(List<Map<String, Object>> data, String whereClause) {
        // Simplified WHERE clause processing - would need more sophisticated parsing
        return data; // For now, return all data
    }

    /**
     * Projects specified columns from the data.
     */
    private List<Map<String, Object>> projectColumns(List<Map<String, Object>> data, List<String> columns) {
        List<Map<String, Object>> result = new ArrayList<>();

        for (Map<String, Object> row : data) {
            Map<String, Object> projectedRow = new HashMap<>();
            for (String column : columns) {
                projectedRow.put(column, row.get(column));
            }
            result.add(projectedRow);
        }

        return result;
    }

    // Getters and setters

    public String getCurrentDatabase() {
        return currentDatabase;
    }

    public void setCurrentDatabase(String currentDatabase) {
        this.currentDatabase = currentDatabase;
    }
}

/**
 * Query result class representing the outcome of query execution.
 */
class QueryResult {
    private boolean success;
    private String message;
    private List<Map<String, Object>> resultData;
    private List<String> columnNames;
    private int affectedRows;
    private long executionTimeMs;

    // Constructors

    /**
     * Constructor for QueryResult.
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

    // Success factory methods

    /**
     * Creates a successful result with message.
     */
    public static QueryResult success(String message) {
        return new QueryResult(true, message);
    }

    /**
     * Creates a successful result with data.
     */
    public static QueryResult successWithData(List<Map<String, Object>> data, List<String> columns) {
        QueryResult result = new QueryResult(true, "Query executed successfully", data);
        result.columnNames = columns != null ? columns : new ArrayList<>();
        return result;
    }

    /**
     * Creates a successful result with affected row count.
     */
    public static QueryResult successWithRowCount(int affectedRows) {
        QueryResult result = new QueryResult(true, affectedRows + " row(s) affected");
        result.affectedRows = affectedRows;
        return result;
    }

    // Error factory methods

    /**
     * Creates an error result with message.
     */
    public static QueryResult error(String message) {
        return new QueryResult(false, message);
    }

    /**
     * Creates an error result with message and exception.
     */
    public static QueryResult error(String message, Exception e) {
        String fullMessage = message + ": " + e.getMessage();
        return new QueryResult(false, fullMessage);
    }

    // Getters and setters

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public List<Map<String, Object>> getResultData() {
        return resultData;
    }

    public List<String> getColumnNames() {
        return columnNames;
    }

    public int getAffectedRows() {
        return affectedRows;
    }

    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    // Utility methods

    /**
     * Checks if the result contains data.
     */
    public boolean hasData() {
        return resultData != null && !resultData.isEmpty();
    }

    /**
     * Gets the number of rows in the result.
     */
    public int getRowCount() {
        return resultData != null ? resultData.size() : 0;
    }

    /**
     * Gets a formatted string representation of the result.
     */
    public String getFormattedResult() {
        StringBuilder sb = new StringBuilder();

        if (!success) {
            sb.append("ERROR: ").append(message);
            return sb.toString();
        }

        sb.append(message).append("\n");

        if (hasData()) {
            // Print column headers
            for (int i = 0; i < columnNames.size(); i++) {
                sb.append(String.format("%-15s", columnNames.get(i)));
                if (i < columnNames.size() - 1)
                    sb.append(" | ");
            }
            sb.append("\n");

            // Print separator line
            for (int i = 0; i < columnNames.size(); i++) {
                sb.append("---------------");
                if (i < columnNames.size() - 1)
                    sb.append("-+-");
            }
            sb.append("\n");

            // Print data rows
            for (Map<String, Object> row : resultData) {
                for (int i = 0; i < columnNames.size(); i++) {
                    String columnName = columnNames.get(i);
                    Object value = row.get(columnName);
                    sb.append(String.format("%-15s", value != null ? value.toString() : "NULL"));
                    if (i < columnNames.size() - 1)
                        sb.append(" | ");
                }
                sb.append("\n");
            }

            sb.append("\n").append(getRowCount()).append(" row(s) in set");
        }

        sb.append(" (").append(executionTimeMs).append(" ms)");

        return sb.toString();
    }

    /**
     * Prints the result to console.
     */
    public void printResult() {
        System.out.println(getFormattedResult());
    }
}