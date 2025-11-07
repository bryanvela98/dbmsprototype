package com.dbms.controller;

import com.dbms.model.Database;
import com.dbms.storage.IStorageProvider;
import java.util.*;

/**
 * Main controller for DBMS operations.
 * Coordinates between different components and manages database operations.
 * Author: Bryan Vela
 */
public class DBMSController {

    private IStorageProvider storageProvider;
    private Map<String, Database> loadedDatabases;

    /**
     * Constructor for DBMSController.
     *
     * @param storageProvider the storage provider
     */
    public DBMSController(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.loadedDatabases = new HashMap<>();
    }

    /**
     * Creates a new database.
     *
     * @param dbName the database name
     * @param userId the user creating the database
     * @return true if successful, false otherwise
     */
    public boolean createDatabase(String dbName, String userId) {
        try {
            if (loadedDatabases.containsKey(dbName)) {
                return false; // Database already exists
            }

            Database newDb = new Database(dbName);
            loadedDatabases.put(dbName, newDb);

            // Persist to storage
            return storageProvider.save("databases/" + dbName, newDb);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Selects a database for use.
     *
     * @param dbName the database name
     * @param userId the user selecting the database
     * @return true if successful, false otherwise
     */
    public boolean selectDatabase(String dbName, String userId) {
        try {
            // Check if database exists in storage
            return storageProvider.exists("databases/" + dbName);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Gets list of databases accessible to user.
     *
     * @param userId the user ID
     * @return list of database names
     */
    public List<String> getDatabaseList(String userId) {
        try {
            // This would typically filter based on user permissions
            return new ArrayList<>(loadedDatabases.keySet());
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * Gets list of tables in a database.
     *
     * @param dbName the database name
     * @return list of table names
     */
    public List<String> getTableList(String dbName) {
        try {
            Database db = loadedDatabases.get(dbName);
            if (db != null) {
                return new ArrayList<>(db.getTableNames());
            }
            return new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
