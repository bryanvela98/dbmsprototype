package com.dbms.storage;

import java.util.List;
import java.util.Map;

/**
 * Interface defining the contract for storage operations in the DBMS.
 * Implements Dependency Inversion Principle by providing abstraction for
 * storage implementations.
 * Author: Bryan Vela
 */
public interface IStorageProvider {

    // Generic storage operations

    /**
     * Saves data with the specified key.
     *
     * @param key  the unique identifier for the data
     * @param data the data object to save
     * @return true if the save operation was successful, false otherwise
     */
    boolean save(String key, Object data);

    /**
     * Loads data of the specified type using the given key.
     *
     * @param <T>  the type of data to load
     * @param key  the unique identifier for the data
     * @param type the class type of the data to load
     * @return the loaded data object, or null if not found or error occurs
     */
    <T> T load(String key, Class<T> type);

    /**
     * Deletes data associated with the specified key.
     *
     * @param key the unique identifier for the data to delete
     * @return true if the delete operation was successful, false otherwise
     */
    boolean delete(String key);

    /**
     * Checks if data exists for the specified key.
     *
     * @param key the unique identifier to check
     * @return true if data exists for the key, false otherwise
     */
    boolean exists(String key);

    // Batch operations

    /**
     * Saves multiple data objects in a single batch operation.
     *
     * @param dataMap a map containing key-value pairs to save
     * @return true if all save operations were successful, false otherwise
     */
    boolean saveAll(Map<String, Object> dataMap);

    /**
     * Loads multiple data objects that match the specified pattern.
     *
     * @param <T>     the type of data to load
     * @param pattern the pattern to match keys (implementation-specific)
     * @param type    the class type of the data to load
     * @return a list of loaded data objects matching the pattern
     */
    <T> List<T> loadAll(String pattern, Class<T> type);

    // Metadata operations

    /**
     * Gets the last modified timestamp for the specified key.
     *
     * @param key the unique identifier for the data
     * @return the last modified timestamp in milliseconds, or -1 if not found
     */
    long getLastModified(String key);

    /**
     * Gets the size of the data associated with the specified key.
     *
     * @param key the unique identifier for the data
     * @return the size in bytes, or -1 if not found
     */
    long getSize(String key);
}