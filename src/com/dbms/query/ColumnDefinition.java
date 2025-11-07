package com.dbms.query;

/**
 * Helper class representing a column definition in CREATE TABLE queries.
 * Contains column metadata including name, data type, and constraints.
 * Author: Bryan Vela
 */
public class ColumnDefinition {

    private String columnName;
    private String dataType;
    private boolean isPrimaryKey;
    private boolean isNotNull;
    private String defaultValue;
    private Integer maxLength;

    /**
     * Constructor for ColumnDefinition.
     *
     * @param name     the column name
     * @param dataType the data type
     */
    public ColumnDefinition(String name, String dataType) {
        this.columnName = name;
        this.dataType = dataType;
        this.isPrimaryKey = false;
        this.isNotNull = false;
        this.defaultValue = null;
        this.maxLength = null;
    }

    /**
     * Gets the column name.
     *
     * @return the column name
     */
    public String getColumnName() {
        return columnName;
    }

    /**
     * Gets the data type.
     *
     * @return the data type
     */
    public String getDataType() {
        return dataType;
    }

    /**
     * Checks if this column is a primary key.
     *
     * @return true if primary key, false otherwise
     */
    public boolean isPrimaryKey() {
        return isPrimaryKey;
    }

    /**
     * Checks if this column is NOT NULL.
     *
     * @return true if NOT NULL, false otherwise
     */
    public boolean isNotNull() {
        return isNotNull;
    }

    /**
     * Gets the default value.
     *
     * @return the default value, or null if none
     */
    public String getDefaultValue() {
        return defaultValue;
    }

    /**
     * Gets the maximum length (for VARCHAR columns).
     *
     * @return the maximum length, or null if not specified
     */
    public Integer getMaxLength() {
        return maxLength;
    }

    // Setters for constraints

    /**
     * Sets whether this column is a primary key.
     *
     * @param isPrimaryKey true to make this a primary key, false otherwise
     */
    public void setPrimaryKey(boolean isPrimaryKey) {
        this.isPrimaryKey = isPrimaryKey;
        // Primary keys are automatically NOT NULL
        if (isPrimaryKey) {
            this.isNotNull = true;
        }
    }

    /**
     * Sets whether this column is NOT NULL.
     *
     * @param isNotNull true to make this NOT NULL, false otherwise
     */
    public void setNotNull(boolean isNotNull) {
        this.isNotNull = isNotNull;
    }

    /**
     * Sets the default value for this column.
     *
     * @param defaultValue the default value
     */
    public void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
    }

    /**
     * Sets the maximum length for this column (VARCHAR only).
     *
     * @param maxLength the maximum length
     */
    public void setMaxLength(Integer maxLength) {
        this.maxLength = maxLength;
    }

    /**
     * Gets the name of the column (alias for getColumnName for compatibility).
     *
     * @return the column name
     */
    public String getName() {
        return columnName;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("ColumnDefinition{");
        sb.append("columnName='").append(columnName).append('\'');
        sb.append(", dataType='").append(dataType).append('\'');

        if (maxLength != null && "VARCHAR".equalsIgnoreCase(dataType)) {
            sb.append("(").append(maxLength).append(")");
        }

        if (isPrimaryKey) {
            sb.append(", PRIMARY KEY");
        }

        if (isNotNull) {
            sb.append(", NOT NULL");
        }

        if (defaultValue != null) {
            sb.append(", DEFAULT '").append(defaultValue).append('\'');
        }

        sb.append('}');
        return sb.toString();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        ColumnDefinition that = (ColumnDefinition) obj;
        return columnName != null ? columnName.equalsIgnoreCase(that.columnName) : that.columnName == null;
    }

    @Override
    public int hashCode() {
        return columnName != null ? columnName.toLowerCase().hashCode() : 0;
    }
}
