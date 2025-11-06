package com.dbms.model;

import java.util.*;

/**
 * Table model class representing a database table with its columns and
 * metadata.
 * Provides operations for managing columns and validating table schema.
 * Author: Bryan Vela
 */
public class Table {

    private String tableName;
    private List<Column> columns;
    private String primaryKeyColumn;
    private int recordCount;
    private Date createdDate;

    /**
     * constructor.
     */
    public Table() {
        this.columns = new ArrayList<>();
        this.recordCount = 0;
        this.createdDate = new Date();
    }

    /**
     * Constructor with table name.
     *
     * @param name the name of the table
     */
    public Table(String name) {
        this();
        this.tableName = name;
    }

    // Core column management methods

    /**
     * Adds a column to the table.
     *
     * @param column the column to add
     * @return true if the column was added successfully, false otherwise
     */
    public boolean addColumn(Column column) {
        if (column == null || column.getColumnName() == null || column.getColumnName().trim().isEmpty()) {
            return false;
        }

        // Check if column already exists
        if (columnExists(column.getColumnName())) {
            System.err.println("Column '" + column.getColumnName() + "' already exists in table '" + tableName + "'");
            return false;
        }

        columns.add(column);
        return true;
    }

    /**
     * Removes a column from the table.
     *
     * @param columnName the name of the column to remove
     * @return true if the column was removed successfully, false otherwise
     */
    public boolean removeColumn(String columnName) {
        if (columnName == null || columnName.trim().isEmpty()) {
            return false;
        }

        // Cannot remove primary key column
        if (columnName.equals(primaryKeyColumn)) {
            System.err.println("Cannot remove primary key column '" + columnName + "'");
            return false;
        }

        Iterator<Column> iterator = columns.iterator();
        while (iterator.hasNext()) {
            Column column = iterator.next();
            if (column.getColumnName().equals(columnName)) {
                iterator.remove();
                return true;
            }
        }

        return false;
    }

    /**
     * Gets a column by name.
     *
     * @param columnName the name of the column
     * @return the column if found, null otherwise
     */
    public Column getColumn(String columnName) {
        if (columnName == null || columnName.trim().isEmpty()) {
            return null;
        }

        for (Column column : columns) {
            if (column.getColumnName().equals(columnName)) {
                return column;
            }
        }

        return null;
    }

    /**
     * Gets all columns in the table.
     *
     * @return a list of all columns
     */
    public List<Column> getAllColumns() {
        return new ArrayList<>(columns);
    }

    /**
     * Sets the primary key column for the table.
     *
     * @param columnName the name of the column to set as primary key
     * @return true if primary key was set successfully, false otherwise
     */
    public boolean setPrimaryKey(String columnName) {
        if (columnName == null || columnName.trim().isEmpty()) {
            return false;
        }

        // Check if column exists
        Column column = getColumn(columnName);
        if (column == null) {
            System.err.println("Column '" + columnName + "' does not exist in table '" + tableName + "'");
            return false;
        }

        // Set the column as primary key
        column.setPrimaryKey(true);
        column.setNotNull(true); // Primary keys are always NOT NULL
        this.primaryKeyColumn = columnName;

        return true;
    }

    /**
     * Validates a row of data against the table schema.
     *
     * @param rowData the row data to validate
     * @return true if the row is valid, false otherwise
     */
    public boolean validateRow(Map<String, Object> rowData) {
        if (rowData == null) {
            return false;
        }

        for (Column column : columns) {
            String columnName = column.getColumnName();
            Object value = rowData.get(columnName);

            // Check NOT NULL constraint
            if (column.isNotNull() && (value == null || value.toString().trim().isEmpty())) {
                System.err.println("Column '" + columnName + "' cannot be null");
                return false;
            }

            // Check data type
            if (value != null && !isValidDataType(value, column.getDataType())) {
                System.err.println(
                        "Invalid data type for column '" + columnName + "'. Expected: " + column.getDataType());
                return false;
            }

            // Check length constraint for VARCHAR
            if (value != null && "VARCHAR".equals(column.getDataType())) {
                String stringValue = value.toString();
                if (column.getMaxLength() > 0 && stringValue.length() > column.getMaxLength()) {
                    System.err.println(
                            "Value too long for column '" + columnName + "'. Max length: " + column.getMaxLength());
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Gets the table schema as a map of column names to data types.
     *
     * @return a map representing the table schema
     */
    public Map<String, String> getSchema() {
        Map<String, String> schema = new LinkedHashMap<>();

        for (Column column : columns) {
            String typeInfo = column.getDataType();
            if ("VARCHAR".equals(column.getDataType()) && column.getMaxLength() > 0) {
                typeInfo += "(" + column.getMaxLength() + ")";
            }
            if (column.isPrimaryKey()) {
                typeInfo += " PRIMARY KEY";
            }
            if (column.isNotNull()) {
                typeInfo += " NOT NULL";
            }

            schema.put(column.getColumnName(), typeInfo);
        }

        return schema;
    }

    // Utility methods

    /**
     * Checks if a column exists in the table.
     *
     * @param columnName the name of the column to check
     * @return true if the column exists, false otherwise
     */
    public boolean columnExists(String columnName) {
        return getColumn(columnName) != null;
    }

    /**
     * Gets the number of columns in the table.
     *
     * @return the number of columns
     */
    public int getColumnCount() {
        return columns.size();
    }

    /**
     * Gets a list of all column names in the table.
     *
     * @return a list of column names
     */
    public List<String> getColumnNames() {
        List<String> names = new ArrayList<>();
        for (Column column : columns) {
            names.add(column.getColumnName());
        }
        return names;
    }

    /**
     * Increments the record count.
     */
    public void incrementRecordCount() {
        this.recordCount++;
    }

    /**
     * Decrements the record count.
     */
    public void decrementRecordCount() {
        if (this.recordCount > 0) {
            this.recordCount--;
        }
    }

    // Serialization methods

    /**
     * Converts the table object to a delimited string for storage.
     *
     * @return the delimited string representation
     */
    public String toDelimitedString() {
        StringBuilder sb = new StringBuilder();

        // Table metadata
        sb.append(escapeDelimiters(tableName != null ? tableName : "")).append("|");
        sb.append(escapeDelimiters(primaryKeyColumn != null ? primaryKeyColumn : "")).append("|");
        sb.append(recordCount).append("|");
        sb.append(createdDate != null ? createdDate.getTime() : 0).append("|");
        sb.append(columns.size()).append("^"); // Use ^ to separate metadata from columns

        // Serialize each column
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sb.append("~"); // Use ~ to separate columns
            }
            sb.append(columns.get(i).toDelimitedString());
        }

        return sb.toString();
    }

    /**
     * Creates a Table object from a delimited string.
     *
     * @param data the delimited string data
     * @return the Table object, or null if parsing fails
     */
    public static Table fromDelimitedString(String data) {
        if (data == null || data.trim().isEmpty()) {
            return null;
        }

        try {
            // Split metadata from column data
            String[] mainParts = data.split("\\^", 2);
            if (mainParts.length < 1) {
                return null;
            }

            // Parse metadata
            String[] metadataParts = mainParts[0].split("\\|", -1);
            if (metadataParts.length != 5) {
                System.err.println("Invalid table metadata format: expected 5 parts, got " + metadataParts.length);
                return null;
            }

            Table table = new Table();
            table.setTableName(unescapeDelimiters(metadataParts[0]));
            table.setPrimaryKeyColumn(unescapeDelimiters(metadataParts[1]));
            table.setRecordCount(Integer.parseInt(metadataParts[2]));

            long createdTime = Long.parseLong(metadataParts[3]);
            table.setCreatedDate(createdTime > 0 ? new Date(createdTime) : null);

            int columnCount = Integer.parseInt(metadataParts[4]);

            // Parse columns if they exist
            if (columnCount > 0 && mainParts.length > 1 && !mainParts[1].trim().isEmpty()) {
                String[] columnParts = mainParts[1].split("~");

                for (String columnPart : columnParts) {
                    if (!columnPart.trim().isEmpty()) {
                        Column column = Column.fromDelimitedString(columnPart.trim());
                        if (column != null) {
                            table.addColumn(column);
                        }
                    }
                }
            }

            return table;
        } catch (Exception e) {
            System.err.println("Error parsing table data: " + e.getMessage());
            return null;
        }
    }

    // Private helper methods

    /**
     * Validates if a value matches the expected data type.
     *
     * @param value    the value to validate
     * @param dataType the expected data type
     * @return true if the value matches the data type, false otherwise
     */
    private boolean isValidDataType(Object value, String dataType) {
        if (value == null) {
            return true; // Null is valid for nullable columns
        }

        String stringValue = value.toString().trim();

        switch (dataType.toUpperCase()) {
            case "INTEGER":
                try {
                    Integer.parseInt(stringValue);
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }

            case "FLOAT":
                try {
                    Float.parseFloat(stringValue);
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }

            case "VARCHAR":
                return true; // Any string is valid for VARCHAR

            case "DATE":
                // Simple date validation (you might want to use a proper date parser)
                return stringValue.matches("\\d{4}-\\d{2}-\\d{2}") ||
                        stringValue.matches("\\d{2}/\\d{2}/\\d{4}");

            default:
                return false;
        }
    }

    /**
     * Escapes delimiter characters in a string.
     *
     * @param input the input string
     * @return the escaped string
     */
    private String escapeDelimiters(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("|", "\\|")
                .replace("~", "\\~")
                .replace("^", "\\^");
    }

    /**
     * Unescapes delimiter characters in a string.
     *
     * @param input the escaped string
     * @return the unescaped string
     */
    private static String unescapeDelimiters(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\\|", "|")
                .replace("\\~", "~")
                .replace("\\^", "^");
    }

    // Getters and setters

    public String getTableName() {
        return tableName;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public List<Column> getColumns() {
        return new ArrayList<>(columns);
    }

    public void setColumns(List<Column> columns) {
        this.columns = columns != null ? new ArrayList<>(columns) : new ArrayList<>();
    }

    public String getPrimaryKeyColumn() {
        return primaryKeyColumn;
    }

    public void setPrimaryKeyColumn(String primaryKeyColumn) {
        this.primaryKeyColumn = primaryKeyColumn;
    }

    public int getRecordCount() {
        return recordCount;
    }

    public void setRecordCount(int recordCount) {
        this.recordCount = Math.max(0, recordCount);
    }

    public Date getCreatedDate() {
        return createdDate != null ? new Date(createdDate.getTime()) : null;
    }

    public void setCreatedDate(Date createdDate) {
        this.createdDate = createdDate != null ? new Date(createdDate.getTime()) : null;
    }

    @Override
    public String toString() {
        return "Table{" +
                "tableName='" + tableName + '\'' +
                ", columnCount=" + columns.size() +
                ", primaryKeyColumn='" + primaryKeyColumn + '\'' +
                ", recordCount=" + recordCount +
                ", createdDate=" + createdDate +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        Table table = (Table) obj;
        return tableName != null ? tableName.equals(table.tableName) : table.tableName == null;
    }

    @Override
    public int hashCode() {
        return tableName != null ? tableName.hashCode() : 0;
    }
}