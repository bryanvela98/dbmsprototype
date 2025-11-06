package com.dbms.model;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Column model class representing a database table column with its properties
 * and constraints.
 * Provides data type validation and value conversion functionality.
 * Author: Bryan Vela
 */
public class Column {

    private String columnName;
    private String dataType;
    private boolean isPrimaryKey;
    private boolean isNotNull;
    private boolean isUnique;
    private String defaultValue;
    private int maxLength;

    /**
     * Default constructor.
     */
    public Column() {
        this.isPrimaryKey = false;
        this.isNotNull = false;
        this.isUnique = false;
        this.maxLength = 0;
    }

    /**
     * constructor with column name and data type.
     *
     * @param name     the name of the column
     * @param dataType the data type of the column
     */
    public Column(String name, String dataType) {
        this();
        this.columnName = name;
        this.dataType = dataType;
    }

    /**
     * Constructor with column name, data type, and max length.
     *
     * @param name      the name of the column
     * @param dataType  the data type of the column
     * @param maxLength the maximum length for VARCHAR columns
     */
    public Column(String name, String dataType, int maxLength) {
        this(name, dataType);
        this.maxLength = maxLength;
    }

    /**
     * Constructor with full column specification.
     *
     * @param name         the name of the column
     * @param dataType     the data type of the column
     * @param maxLength    the maximum length for VARCHAR columns
     * @param isNotNull    whether the column is NOT NULL
     * @param isPrimaryKey whether the column is a primary key
     */
    public Column(String name, String dataType, int maxLength, boolean isNotNull, boolean isPrimaryKey) {
        this(name, dataType, maxLength);
        this.isNotNull = isNotNull;
        this.isPrimaryKey = isPrimaryKey;

        // Primary keys are always NOT NULL and UNIQUE
        if (isPrimaryKey) {
            this.isNotNull = true;
            this.isUnique = true;
        }
    }

    /**
     * Validates a value against this column's constraints and data type.
     *
     * @param value the value to validate
     * @return true if the value is valid for this column, false otherwise
     */
    public boolean validateValue(Object value) {
        // Check NOT NULL constraint
        if (isNotNull && (value == null || (value instanceof String && ((String) value).trim().isEmpty()))) {
            return false;
        }

        // Null values are valid for nullable columns
        if (value == null) {
            return true;
        }

        // Check data type
        if (!isValidDataType(value)) {
            return false;
        }

        // Check length constraint for VARCHAR
        if ("VARCHAR".equalsIgnoreCase(dataType) && maxLength > 0) {
            String stringValue = value.toString();
            if (stringValue.length() > maxLength) {
                return false;
            }
        }

        return true;
    }

    /**
     * Converts a string value to the appropriate data type for this column.
     *
     * @param stringValue the string value to convert
     * @return the converted value, or null if conversion fails
     */
    public Object convertValue(String stringValue) {
        if (stringValue == null) {
            return null;
        }

        String trimmedValue = stringValue.trim();

        // Handle empty strings
        if (trimmedValue.isEmpty()) {
            return isNotNull ? null : "";
        }

        try {
            switch (dataType.toUpperCase()) {
                case "INTEGER":
                    return Integer.parseInt(trimmedValue);

                case "FLOAT":
                case "DOUBLE":
                    return Double.parseDouble(trimmedValue);

                case "VARCHAR":
                case "TEXT":
                    // Check length constraint
                    if (maxLength > 0 && trimmedValue.length() > maxLength) {
                        return null; // Value too long
                    }
                    return trimmedValue;

                case "DATE":
                    return parseDate(trimmedValue);

                case "BOOLEAN":
                    return Boolean.parseBoolean(trimmedValue) ||
                            "1".equals(trimmedValue) ||
                            "yes".equalsIgnoreCase(trimmedValue) ||
                            "true".equalsIgnoreCase(trimmedValue);

                default:
                    return trimmedValue; // Default to string
            }
        } catch (Exception e) {
            return null; // Conversion failed
        }
    }

    /**
     * Gets a string representation of the column's data type with constraints.
     *
     * @return the formatted data type string
     */
    public String getFormattedDataType() {
        StringBuilder sb = new StringBuilder(dataType.toUpperCase());

        if ("VARCHAR".equalsIgnoreCase(dataType) && maxLength > 0) {
            sb.append("(").append(maxLength).append(")");
        }

        if (isPrimaryKey) {
            sb.append(" PRIMARY KEY");
        } else {
            if (isUnique) {
                sb.append(" UNIQUE");
            }
            if (isNotNull) {
                sb.append(" NOT NULL");
            }
        }

        if (defaultValue != null && !defaultValue.trim().isEmpty()) {
            sb.append(" DEFAULT '").append(defaultValue).append("'");
        }

        return sb.toString();
    }

    // Serialization methods

    /**
     * Converts the column object to a delimited string for storage.
     *
     * @return the delimited string representation
     */
    public String toDelimitedString() {
        StringBuilder sb = new StringBuilder();

        sb.append(escapeDelimiters(columnName != null ? columnName : "")).append("|");
        sb.append(escapeDelimiters(dataType != null ? dataType : "")).append("|");
        sb.append(isPrimaryKey).append("|");
        sb.append(isNotNull).append("|");
        sb.append(isUnique).append("|");
        sb.append(escapeDelimiters(defaultValue != null ? defaultValue : "")).append("|");
        sb.append(maxLength);

        return sb.toString();
    }

    /**
     * Creates a Column object from a delimited string.
     *
     * @param data the delimited string data
     * @return the Column object, or null if parsing fails
     */
    public static Column fromDelimitedString(String data) {
        if (data == null || data.trim().isEmpty()) {
            return null;
        }

        try {
            String[] parts = data.split("\\|", -1); // -1 to include empty strings

            if (parts.length != 7) {
                System.err.println("Invalid column data format: expected 7 parts, got " + parts.length);
                return null;
            }

            Column column = new Column();
            column.setColumnName(unescapeDelimiters(parts[0]));
            column.setDataType(unescapeDelimiters(parts[1]));
            column.setPrimaryKey(Boolean.parseBoolean(parts[2]));
            column.setNotNull(Boolean.parseBoolean(parts[3]));
            column.setUnique(Boolean.parseBoolean(parts[4]));
            column.setDefaultValue(unescapeDelimiters(parts[5]));
            column.setMaxLength(Integer.parseInt(parts[6]));

            return column;
        } catch (Exception e) {
            System.err.println("Error parsing column data: " + e.getMessage());
            return null;
        }
    }

    // Private helper methods

    /**
     * Validates if a value matches this column's data type.
     *
     * @param value the value to validate
     * @return true if the value matches the data type, false otherwise
     */
    private boolean isValidDataType(Object value) {
        if (value == null) {
            return true;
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
            case "DOUBLE":
                try {
                    Double.parseDouble(stringValue);
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }

            case "VARCHAR":
            case "TEXT":
                return true; // Any string is valid

            case "DATE":
                return parseDate(stringValue) != null;

            case "BOOLEAN":
                return stringValue.matches("(?i)(true|false|1|0|yes|no)");

            default:
                return true; // Unknown types default to valid
        }
    }

    /**
     * Parses a date string using common date formats.
     *
     * @param dateString the date string to parse
     * @return the parsed Date object, or null if parsing fails
     */
    private Date parseDate(String dateString) {
        if (dateString == null || dateString.trim().isEmpty()) {
            return null;
        }

        String[] patterns = {
                "yyyy-MM-dd",
                "MM/dd/yyyy",
                "dd/MM/yyyy",
                "yyyy/MM/dd",
                "dd-MM-yyyy"
        };

        for (String pattern : patterns) {
            try {
                SimpleDateFormat formatter = new SimpleDateFormat(pattern);
                formatter.setLenient(false);
                return formatter.parse(dateString.trim());
            } catch (ParseException e) {
                // Try next pattern
            }
        }

        return null; // No pattern matched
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

    public String getColumnName() {
        return columnName;
    }

    public void setColumnName(String columnName) {
        this.columnName = columnName;
    }

    public String getDataType() {
        return dataType;
    }

    public void setDataType(String dataType) {
        this.dataType = dataType;
    }

    public boolean isPrimaryKey() {
        return isPrimaryKey;
    }

    public void setPrimaryKey(boolean primaryKey) {
        isPrimaryKey = primaryKey;
        // Primary keys are always NOT NULL and UNIQUE
        if (primaryKey) {
            this.isNotNull = true;
            this.isUnique = true;
        }
    }

    public boolean isNotNull() {
        return isNotNull;
    }

    public void setNotNull(boolean notNull) {
        isNotNull = notNull;
    }

    public boolean isUnique() {
        return isUnique;
    }

    public void setUnique(boolean unique) {
        isUnique = unique;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
    }

    public int getMaxLength() {
        return maxLength;
    }

    public void setMaxLength(int maxLength) {
        this.maxLength = Math.max(0, maxLength);
    }

    @Override
    public String toString() {
        return "Column{" +
                "columnName='" + columnName + '\'' +
                ", dataType='" + dataType + '\'' +
                ", isPrimaryKey=" + isPrimaryKey +
                ", isNotNull=" + isNotNull +
                ", isUnique=" + isUnique +
                ", defaultValue='" + defaultValue + '\'' +
                ", maxLength=" + maxLength +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        Column column = (Column) obj;
        return columnName != null ? columnName.equals(column.columnName) : column.columnName == null;
    }

    @Override
    public int hashCode() {
        return columnName != null ? columnName.hashCode() : 0;
    }
}