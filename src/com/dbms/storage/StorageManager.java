package com.dbms.storage;

import com.dbms.util.Constants;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Concrete implementation of storage operations using custom file format.
 * Manages data persistence with delimiter-based serialization.
 * Author: Bryan Vela
 */

public class StorageManager implements IStorageProvider {

    private final FileHandler fileHandler;
    private final String baseDirectory;
    private final Map<String, String> pathMappings; // key -> file path

    /**
     * Constructor initializes the storage manager with base directory.
     *
     * @param baseDirectory the root directory for all storage operations
     */
    public StorageManager(String baseDirectory) {
        this.fileHandler = new FileHandler();
        this.baseDirectory = baseDirectory.endsWith("/") ? baseDirectory : baseDirectory + "/";
        this.pathMappings = new HashMap<>();
        initializeDirectoryStructure();
    }

    // IStorageProvider implementation
    @Override
    public boolean save(String key, Object data) {
        if (key == null || data == null) {
            return false;
        }

        try {
            String filePath = getFilePath(key);
            String serializedData = serializeObject(data);

            fileHandler.acquireFileLock(filePath);
            boolean result = fileHandler.writeToFile(filePath, serializedData);
            fileHandler.releaseFileLock(filePath);

            return result;
        } catch (Exception e) {
            System.err.println("Error saving data for key: " + key + " - " + e.getMessage());
            return false;
        }
    }

    @Override
    public <T> T load(String key, Class<T> type) {
        if (key == null || type == null) {
            return null;
        }

        try {
            String filePath = getFilePath(key);
            if (!fileHandler.fileExists(filePath)) {
                return null;
            }

            fileHandler.acquireFileLock(filePath);
            String data = fileHandler.readFromFile(filePath);
            fileHandler.releaseFileLock(filePath);

            if (data == null || data.trim().isEmpty()) {
                return null;
            }

            return deserializeObject(data, type);
        } catch (Exception e) {
            System.err.println("Error loading data for key: " + key + " - " + e.getMessage());
            return null;
        }
    }

    @Override
    public boolean delete(String key) {
        if (key == null) {
            return false;
        }

        try {
            String filePath = getFilePath(key);
            fileHandler.acquireFileLock(filePath);
            boolean result = fileHandler.deleteFile(filePath);
            fileHandler.releaseFileLock(filePath);

            pathMappings.remove(key);
            return result;
        } catch (Exception e) {
            System.err.println("Error deleting data for key: " + key + " - " + e.getMessage());
            return false;
        }
    }

    @Override
    public boolean exists(String key) {
        if (key == null) {
            return false;
        }

        String filePath = getFilePath(key);
        return fileHandler.fileExists(filePath);
    }

    @Override
    public boolean saveAll(Map<String, Object> dataMap) {
        if (dataMap == null || dataMap.isEmpty()) {
            return true;
        }

        boolean allSuccessful = true;
        for (Map.Entry<String, Object> entry : dataMap.entrySet()) {
            if (!save(entry.getKey(), entry.getValue())) {
                allSuccessful = false;
            }
        }

        return allSuccessful;
    }

    @Override
    public <T> List<T> loadAll(String pattern, Class<T> type) {
        List<T> results = new ArrayList<>();

        if (pattern == null || type == null) {
            return results;
        }

        try {
            Pattern regex = Pattern.compile(pattern);

            for (String key : pathMappings.keySet()) {
                if (regex.matcher(key).matches()) {
                    T data = load(key, type);
                    if (data != null) {
                        results.add(data);
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Error loading data with pattern: " + pattern + " - " + e.getMessage());
        }

        return results;
    }

    @Override
    public long getLastModified(String key) {
        if (key == null) {
            return -1;
        }

        try {
            String filePath = getFilePath(key);
            if (!fileHandler.fileExists(filePath)) {
                return -1;
            }

            return Files.getLastModifiedTime(Paths.get(filePath)).toMillis();
        } catch (Exception e) {
            System.err.println("Error getting last modified time for key: " + key + " - " + e.getMessage());
            return -1;
        }
    }

    @Override
    public long getSize(String key) {
        if (key == null) {
            return -1;
        }

        try {
            String filePath = getFilePath(key);
            if (!fileHandler.fileExists(filePath)) {
                return -1;
            }

            return Files.size(Paths.get(filePath));
        } catch (Exception e) {
            System.err.println("Error getting size for key: " + key + " - " + e.getMessage());
            return -1;
        }
    }

    // INTERNAL METHODS

    /**
     * Maps storage keys to appropriate file paths based on data type.
     *
     * @param key the storage key
     * @return the corresponding file path
     */
    private String getFilePath(String key) {
        if (pathMappings.containsKey(key)) {
            return pathMappings.get(key);
        }

        String filePath;

        // User-related data
        if (key.equals("users")) {
            filePath = baseDirectory + "users/users.dat";
        } else if (key.startsWith("user_")) {
            String userId = key.substring("user_".length());
            filePath = baseDirectory + "users/" + userId + ".dat";
        }
        // Database-related data
        else if (key.equals("database_metadata")) {
            filePath = baseDirectory + "database/metadata.dat";
        } else if (key.startsWith("databases/")) {
            // Handle database files like "databases/mydb"
            String dbName = key.substring("databases/".length());
            filePath = baseDirectory + "database/" + dbName + ".dat";
        } else if (key.startsWith("table_schema_")) {
            String tableName = key.substring("table_schema_".length());
            filePath = baseDirectory + "database/tables/" + tableName + "_schema.dat";
        } else if (key.startsWith("table_data_")) {
            String tableName = key.substring("table_data_".length());
            filePath = baseDirectory + "database/tables/" + tableName + "_data.dat";
        }
        // Audit logs
        else if (key.startsWith("audit_")) {
            String logId = key.substring("audit_".length());
            filePath = baseDirectory + "logs/audit/" + logId + ".dat";
        }
        // Security-related files
        else if (key.startsWith("security_") || key.startsWith("session_")) {
            filePath = baseDirectory + "security/" + key.replaceAll("[^a-zA-Z0-9_-]", "_") + ".dat";
        }
        // Transaction logs
        else if (key.startsWith("transaction_") || key.startsWith("tx_")) {
            filePath = baseDirectory + "logs/transactions/" + key.replaceAll("[^a-zA-Z0-9_-]", "_") + ".dat";
        }
        // Index files
        else if (key.startsWith("index_")) {
            String indexName = key.substring("index_".length());
            filePath = baseDirectory + "indexes/" + indexName + ".dat";
        }
        // Configuration files
        else if (key.startsWith("config_") || key.equals("system_config")) {
            filePath = baseDirectory + "config/" + key.replaceAll("[^a-zA-Z0-9_-]", "_") + ".dat";
        }
        // Default fallback for unrecognized keys
        else {
            filePath = baseDirectory + "general/" + key.replaceAll("[^a-zA-Z0-9_-]", "_") + ".dat";
        }

        pathMappings.put(key, filePath);
        return filePath;
    }

    /**
     * Serializes an object to custom delimiter format.
     *
     * @param data the object to serialize
     * @return the serialized string representation
     */
    private String serializeObject(Object data) {
        if (data == null) {
            return "";
        }

        try {
            if (data instanceof String) {
                return fileHandler.escapeSpecialChars((String) data);
            } else if (data instanceof Number || data instanceof Boolean) {
                return fileHandler.escapeSpecialChars(data.toString());
            } else if (data instanceof Date) {
                // Handle Date objects by converting to timestamp
                Date date = (Date) data;
                return "DATE:" + date.getTime();
            } else if (data instanceof List) {
                List<?> list = (List<?>) data;
                List<String> serializedItems = new ArrayList<>();
                for (Object item : list) {
                    serializedItems.add(serializeObject(item));
                }
                return String.join(Constants.RECORD_DELIMITER, serializedItems);
            } else if (data instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) data;
                List<String> pairs = new ArrayList<>();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    String key = serializeObject(entry.getKey());
                    String value = serializeObject(entry.getValue());
                    pairs.add(key + Constants.FIELD_DELIMITER + value);
                }
                return String.join(Constants.RECORD_DELIMITER, pairs);
            } else {
                // Handle complex objects using reflection
                return serializeComplexObject(data);
            }
        } catch (Exception e) {
            System.err.println("Error serializing object: " + e.getMessage());
            return "";
        }
    }

    /**
     * Deserializes a string to the specified object type.
     *
     * @param <T>  the target type
     * @param data the serialized data string
     * @param type the target class type
     * @return the deserialized object
     */
    @SuppressWarnings("unchecked")
    private <T> T deserializeObject(String data, Class<T> type) {
        if (data == null || data.trim().isEmpty()) {
            return null;
        }

        try {
            String unescapedData = fileHandler.unescapeSpecialChars(data.trim());

            if (type == String.class) {
                return (T) unescapedData;
            } else if (type == Integer.class || type == int.class) {
                return (T) Integer.valueOf(unescapedData);
            } else if (type == Long.class || type == long.class) {
                return (T) Long.valueOf(unescapedData);
            } else if (type == Double.class || type == double.class) {
                return (T) Double.valueOf(unescapedData);
            } else if (type == Boolean.class || type == boolean.class) {
                return (T) Boolean.valueOf(unescapedData);
            } else if (type == Date.class) {
                // Handle Date objects by parsing timestamp
                if (unescapedData.startsWith("DATE:")) {
                    long timestamp = Long.parseLong(unescapedData.substring(5));
                    return (T) new Date(timestamp);
                } else {
                    // Fallback for legacy format
                    return (T) new Date(Long.parseLong(unescapedData));
                }
            } else if (type == List.class) {
                String[] items = data.split(Pattern.quote(Constants.RECORD_DELIMITER));
                List<Object> list = new ArrayList<>();
                for (String item : items) {
                    if (!item.trim().isEmpty()) {
                        list.add(fileHandler.unescapeSpecialChars(item.trim()));
                    }
                }
                return (T) list;
            } else if (type == Map.class) {
                String[] pairs = data.split(Pattern.quote(Constants.RECORD_DELIMITER));
                Map<String, Object> map = new HashMap<>();
                for (String pair : pairs) {
                    if (!pair.trim().isEmpty()) {
                        String[] keyValue = pair.split(Pattern.quote(Constants.FIELD_DELIMITER), 2);
                        if (keyValue.length == 2) {
                            map.put(fileHandler.unescapeSpecialChars(keyValue[0].trim()),
                                    fileHandler.unescapeSpecialChars(keyValue[1].trim()));
                        }
                    }
                }
                return (T) map;
            } else {
                // Handle complex objects
                return deserializeComplexObject(data, type);
            }
        } catch (Exception e) {
            System.err.println("Error deserializing object: " + e.getMessage());
            return null;
        }
    }

    /**
     * Serializes complex objects using reflection.
     *
     * @param obj the object to serialize
     * @return the serialized string
     */
    private String serializeComplexObject(Object obj) {
        try {
            Class<?> clazz = obj.getClass();
            Field[] fields = clazz.getDeclaredFields();
            List<String> fieldValues = new ArrayList<>();

            for (Field field : fields) {
                // Skip static, final, or transient fields
                int modifiers = field.getModifiers();
                if (java.lang.reflect.Modifier.isStatic(modifiers) || 
                    java.lang.reflect.Modifier.isFinal(modifiers) ||
                    java.lang.reflect.Modifier.isTransient(modifiers)) {
                    continue;
                }
                
                field.setAccessible(true);
                Object value = field.get(obj);
                String serializedValue = serializeObject(value);
                fieldValues.add(field.getName() + Constants.FIELD_DELIMITER + serializedValue);
            }

            return String.join(Constants.RECORD_DELIMITER, fieldValues);
        } catch (Exception e) {
            System.err.println("Error serializing complex object: " + e.getMessage());
            return "";
        }
    }

    /**
     * Deserializes complex objects using reflection.
     *
     * @param <T>  the target type
     * @param data the serialized data
     * @param type the target class
     * @return the deserialized object
     */
    private <T> T deserializeComplexObject(String data, Class<T> type) {
        try {
            T instance = type.getDeclaredConstructor().newInstance();
            String[] fieldPairs = data.split(Pattern.quote(Constants.RECORD_DELIMITER));

            for (String pair : fieldPairs) {
                if (!pair.trim().isEmpty()) {
                    String[] nameValue = pair.split(Pattern.quote(Constants.FIELD_DELIMITER), 2);
                    if (nameValue.length == 2) {
                        String fieldName = fileHandler.unescapeSpecialChars(nameValue[0].trim());
                        String fieldValue = nameValue[1].trim();

                        try {
                            Field field = type.getDeclaredField(fieldName);
                            
                            // Skip static, final, or transient fields
                            int modifiers = field.getModifiers();
                            if (java.lang.reflect.Modifier.isStatic(modifiers) || 
                                java.lang.reflect.Modifier.isFinal(modifiers) ||
                                java.lang.reflect.Modifier.isTransient(modifiers)) {
                                continue;
                            }
                            
                            field.setAccessible(true);
                            Object deserializedValue = deserializeObject(fieldValue, field.getType());
                            field.set(instance, deserializedValue);
                        } catch (NoSuchFieldException e) {
                            // Skip fields that no longer exist in the class definition
                            System.err.println("Skipping field that no longer exists: " + fieldName);
                        }
                    }
                }
            }

            return instance;
        } catch (Exception e) {
            System.err.println("Error deserializing complex object: " + e.getMessage());
            return null;
        }
    }

    /**
     * Initializes the directory structure for storage operations.
     */
    private void initializeDirectoryStructure() {
        try {
            // Core directories
            fileHandler.createDirectory(baseDirectory + "users");
            fileHandler.createDirectory(baseDirectory + "database");
            fileHandler.createDirectory(baseDirectory + "database/tables");
            fileHandler.createDirectory(baseDirectory + "indexes");
            fileHandler.createDirectory(baseDirectory + "temp");

            // Log directories
            fileHandler.createDirectory(baseDirectory + "logs");
            fileHandler.createDirectory(baseDirectory + "logs/audit");
            fileHandler.createDirectory(baseDirectory + "logs/transactions");

            // Security directory
            fileHandler.createDirectory(baseDirectory + "security");

            // Configuration directory
            fileHandler.createDirectory(baseDirectory + "config");

            // General directory for uncategorized files
            fileHandler.createDirectory(baseDirectory + "general");

        } catch (Exception e) {
            System.err.println("Error initializing directory structure: " + e.getMessage());
        }
    }
}
