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