package com.dbms.model;

import java.util.*;

/**
 * Database model class representing a database with its tables and metadata.
 * Provides operations for managing tables within a database.
 * Author: Bryan Vela
 */
public class Database {

    private String databaseName;
    private List<Table> tables;
    private Date createdDate;
    private boolean isActive;

    /**
     * constructor.
     */
    public Database() {
        this.tables = new ArrayList<>();
        this.createdDate = new Date();
        this.isActive = true;
    }

    /**
     * Constructor with database name.
     *
     * @param name the name of the database
     */
    public Database(String name) {
        this();
        this.databaseName = name;
    }

    // Core table management methods

    /**
     * Adds a table to the database.
     *
     * @param table the table to add
     * @return true if the table was added successfully, false otherwise
     */
    public boolean addTable(Table table) {
        if (table == null || table.getTableName() == null || table.getTableName().trim().isEmpty()) {
            return false;
        }

        // Check if table already exists
        if (tableExists(table.getTableName())) {
            System.err
                    .println("Table '" + table.getTableName() + "' already exists in database '" + databaseName + "'");
            return false;
        }

        tables.add(table);
        return true;
    }

    /**
     * Removes a table from the database.
     *
     * @param tableName the name of the table to remove
     * @return true if the table was removed successfully, false otherwise
     */
    public boolean removeTable(String tableName) {
        if (tableName == null || tableName.trim().isEmpty()) {
            return false;
        }

        Iterator<Table> iterator = tables.iterator();
        while (iterator.hasNext()) {
            Table table = iterator.next();
            if (table.getTableName().equals(tableName)) {
                iterator.remove();
                return true;
            }
        }

        return false;
    }

    /**
     * Gets a table by name.
     *
     * @param tableName the name of the table
     * @return the table if found, null otherwise
     */
    public Table getTable(String tableName) {
        if (tableName == null || tableName.trim().isEmpty()) {
            return null;
        }

        for (Table table : tables) {
            if (table.getTableName().equals(tableName)) {
                return table;
            }
        }

        return null;
    }

    /**
     * Gets all tables in the database.
     *
     * @return a list of all tables
     */
    public List<Table> getAllTables() {
        return new ArrayList<>(tables);
    }

    /**
     * Checks if a table exists in the database.
     *
     * @param tableName the name of the table to check
     * @return true if the table exists, false otherwise
     */
    public boolean tableExists(String tableName) {
        return getTable(tableName) != null;
    }

    // Utility methods

    /**
     * Gets the number of tables in the database.
     *
     * @return the number of tables
     */
    public int getTableCount() {
        return tables.size();
    }

    /**
     * Gets a list of all table names in the database.
     *
     * @return a list of table names
     */
    public List<String> getTableNames() {
        List<String> names = new ArrayList<>();
        for (Table table : tables) {
            names.add(table.getTableName());
        }
        return names;
    }

    /**
     * Checks if the database is empty (has no tables).
     *
     * @return true if the database is empty, false otherwise
     */
    public boolean isEmpty() {
        return tables.isEmpty();
    }

    // Serialization methods

    /**
     * Converts the database object to a delimited string for storage.
     *
     * @return the delimited string representation
     */
    public String toDelimitedString() {
        StringBuilder sb = new StringBuilder();

        // Database metadata
        sb.append(escapeDelimiters(databaseName != null ? databaseName : "")).append("|");
        sb.append(createdDate != null ? createdDate.getTime() : 0).append("|");
        sb.append(isActive).append("|");
        sb.append(tables.size()).append("^"); // Use ^ to separate metadata from tables

        // Serialize each table
        for (int i = 0; i < tables.size(); i++) {
            if (i > 0) {
                sb.append("~"); // Use ~ to separate tables
            }
            sb.append(tables.get(i).toDelimitedString());
        }

        return sb.toString();
    }

    /**
     * Creates a Database object from a delimited string.
     *
     * @param data the delimited string data
     * @return the Database object, or null if parsing fails
     */
    public static Database fromDelimitedString(String data) {
        if (data == null || data.trim().isEmpty()) {
            return null;
        }

        try {
            // Split metadata from table data
            String[] mainParts = data.split("\\^", 2);
            if (mainParts.length < 1) {
                return null;
            }

            // Parse metadata
            String[] metadataParts = mainParts[0].split("\\|", -1);
            if (metadataParts.length != 4) {
                System.err.println("Invalid database metadata format: expected 4 parts, got " + metadataParts.length);
                return null;
            }

            Database database = new Database();
            database.setDatabaseName(unescapeDelimiters(metadataParts[0]));

            long createdTime = Long.parseLong(metadataParts[1]);
            database.setCreatedDate(createdTime > 0 ? new Date(createdTime) : null);

            database.setActive(Boolean.parseBoolean(metadataParts[2]));

            int tableCount = Integer.parseInt(metadataParts[3]);

            // Parse tables if they exist
            if (tableCount > 0 && mainParts.length > 1 && !mainParts[1].trim().isEmpty()) {
                String[] tableParts = mainParts[1].split("~");

                for (String tablePart : tableParts) {
                    if (!tablePart.trim().isEmpty()) {
                        Table table = Table.fromDelimitedString(tablePart.trim());
                        if (table != null) {
                            database.addTable(table);
                        }
                    }
                }
            }

            return database;
        } catch (Exception e) {
            System.err.println("Error parsing database data: " + e.getMessage());
            return null;
        }
    }

    // Getters and setters

    public String getDatabaseName() {
        return databaseName;
    }

    public void setDatabaseName(String databaseName) {
        this.databaseName = databaseName;
    }

    public List<Table> getTables() {
        return new ArrayList<>(tables);
    }

    public void setTables(List<Table> tables) {
        this.tables = tables != null ? new ArrayList<>(tables) : new ArrayList<>();
    }

    public Date getCreatedDate() {
        return createdDate != null ? new Date(createdDate.getTime()) : null;
    }

    public void setCreatedDate(Date createdDate) {
        this.createdDate = createdDate != null ? new Date(createdDate.getTime()) : null;
    }

    public boolean isActive() {
        return isActive;
    }

    public void setActive(boolean active) {
        isActive = active;
    }

    // Private helper methods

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

    @Override
    public String toString() {
        return "Database{" +
                "databaseName='" + databaseName + '\'' +
                ", tableCount=" + tables.size() +
                ", createdDate=" + createdDate +
                ", isActive=" + isActive +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        Database database = (Database) obj;
        return databaseName != null ? databaseName.equals(database.databaseName) : database.databaseName == null;
    }

    @Override
    public int hashCode() {
        return databaseName != null ? databaseName.hashCode() : 0;
    }
}