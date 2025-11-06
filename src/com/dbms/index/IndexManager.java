package com.dbms.index;

import com.dbms.storage.IStorageProvider;
import java.util.*;

/**
 * High-level interface to manage multiple indexes and coordinate with storage.
 * Manages B-Tree indexes for different tables and provides index operations.
 * Author: Bryan Vela
 */
public class IndexManager {

    private Map<String, BTree> tableIndexes; // tableName -> BTree
    private IStorageProvider storageProvider;
    private String indexStoragePath;
    private final int btreeOrder;

    /**
     * Constructor
     *
     * @param storageProvider the storage provider for persistence
     */
    public IndexManager(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.tableIndexes = new HashMap<>();
        this.indexStoragePath = "indexes/";
        this.btreeOrder = 5; // Default B-Tree order
        initializeIndexStorage();
    }

    // INDEX LYFECYCLE METHODS

    /**
     * Creates a new index for the specified table and column.
     *
     * @param tableName  the name of the table
     * @param columnName the name of the column to index
     * @return true if index creation was successful, false otherwise
     */
    public boolean createIndex(String tableName, String columnName) {
        if (tableName == null || columnName == null) {
            return false;
        }

        try {
            String indexKey = getIndexKey(tableName, columnName);

            // verify if index already exists
            if (tableIndexes.containsKey(indexKey)) {
                System.out.println("Index already exists for table: " + tableName + ", column: " + columnName);
                return true;
            }

            // Create new B-Tree index
            BTree btree = new BTree(btreeOrder);
            tableIndexes.put(indexKey, btree);

            // save the new index
            boolean saved = saveIndex(indexKey);
            if (!saved) {
                tableIndexes.remove(indexKey);
                return false;
            }

            System.out.println("Created index for table: " + tableName + ", column: " + columnName);
            return true;
        } catch (Exception e) {
            System.err.println("Error creating index for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Loads an existing index from storage.
     *
     * @param tableName the name of the table
     * @return true if index loading was successful, false otherwise
     */
    public boolean loadIndex(String tableName) {
        if (tableName == null) {
            return false;
        }

        try {
            String indexKey = tableName;

            // Check if already loaded
            if (tableIndexes.containsKey(indexKey)) {
                return true;
            }

            // Try to load from storage
            String storageKey = "index_" + indexKey;
            IndexMetadata metadata = storageProvider.load(storageKey, IndexMetadata.class);

            if (metadata != null) {
                BTree btree = reconstructBTreeFromMetadata(metadata);
                if (btree != null) {
                    tableIndexes.put(indexKey, btree);
                    System.out.println("Loaded index for table: " + tableName);
                    return true;
                }
            }

            return false;
        } catch (Exception e) {
            System.err.println("Error loading index for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Saves an index to storage.
     *
     * @param tableName the name of the table
     * @return true if index saving was successful, false otherwise
     */
    public boolean saveIndex(String tableName) {
        if (tableName == null) {
            return false;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                return false;
            }

            // convert B-Tree to serializable metadata
            IndexMetadata metadata = createIndexMetadata(btree);
            String storageKey = "index_" + indexKey;

            boolean saved = storageProvider.save(storageKey, metadata);
            if (saved) {
                System.out.println("Saved index for table: " + tableName);
            }

            return saved;
        } catch (Exception e) {
            System.err.println("Error saving index for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Drops an index from memory and storage.
     *
     * @param tableName the name of the table
     * @return true if index dropping was successful, false otherwise
     */
    public boolean dropIndex(String tableName) {
        if (tableName == null) {
            return false;
        }

        try {
            String indexKey = tableName;

            // Remove from memory
            tableIndexes.remove(indexKey);

            // Remove from storage
            String storageKey = "index_" + indexKey;
            boolean deleted = storageProvider.delete(storageKey);

            System.out.println("Dropped index for table: " + tableName);
            return deleted;
        } catch (Exception e) {
            System.err.println("Error dropping index for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    // INDEX OPERATION METHODS

    /**
     * Inserts an entry into the specified table's index.
     *
     * @param tableName   the name of the table
     * @param key         the key to insert
     * @param filePointer the file pointer associated with the key
     * @return true if insertion was successful, false otherwise
     */
    public boolean insertEntry(String tableName, String key, String filePointer) {
        if (tableName == null || key == null || filePointer == null) {
            return false;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // Try to load index if not in memory
                if (!loadIndex(tableName)) {
                    // Create new index if doesn't exist
                    if (!createIndex(tableName, "default")) {
                        return false;
                    }
                    btree = tableIndexes.get(indexKey);
                } else {
                    btree = tableIndexes.get(indexKey);
                }
            }

            return btree.insert(key, filePointer);
        } catch (Exception e) {
            System.err.println("Error inserting entry for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Searches for an entry in the specified table's index.
     *
     * @param tableName the name of the table
     * @param key       the key to search for
     * @return the file pointer if found, null otherwise
     */
    public String searchEntry(String tableName, String key) {
        if (tableName == null || key == null) {
            return null;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // Try to load index if not in memory
                if (!loadIndex(tableName)) {
                    return null;
                }
                btree = tableIndexes.get(indexKey);
            }

            return btree.search(key);
        } catch (Exception e) {
            System.err.println("Error searching entry for table: " + tableName + " - " + e.getMessage());
            return null;
        }
    }

    /**
     * Deletes an entry from the specified table's index.
     *
     * @param tableName the name of the table
     * @param key       the key to delete
     * @return true if deletion was successful, false otherwise
     */
    public boolean deleteEntry(String tableName, String key) {
        if (tableName == null || key == null) {
            return false;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // Try to load index if not in memory
                if (!loadIndex(tableName)) {
                    return false;
                }
                btree = tableIndexes.get(indexKey);
            }

            return btree.delete(key);
        } catch (Exception e) {
            System.err.println("Error deleting entry for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Updates an entry in the specified table's index.
     *
     * @param tableName   the name of the table
     * @param oldKey      the old key to replace
     * @param newKey      the new key
     * @param filePointer the file pointer associated with the new key
     * @return true if update was successful, false otherwise
     */
    public boolean updateEntry(String tableName, String oldKey, String newKey, String filePointer) {
        if (tableName == null || oldKey == null || newKey == null || filePointer == null) {
            return false;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // ttry to load index if not in memory
                if (!loadIndex(tableName)) {
                    return false;
                }
                btree = tableIndexes.get(indexKey);
            }

            // Delete old entry and insert new one
            btree.delete(oldKey);
            return btree.insert(newKey, filePointer);
        } catch (Exception e) {
            System.err.println("Error updating entry for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    // QUERY SUPPORT METHODS

    /**
     * Performs a range search on the specified table's index.
     *
     * @param tableName the name of the table
     * @param startKey  the start of the range (inclusive)
     * @param endKey    the end of the range (inclusive)
     * @return a list of file pointers for keys in the range
     */
    public List<String> rangeSearch(String tableName, String startKey, String endKey) {
        List<String> result = new ArrayList<>();

        if (tableName == null || startKey == null || endKey == null) {
            return result;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // Try to load index if not in memory
                if (!loadIndex(tableName)) {
                    return result;
                }
                btree = tableIndexes.get(indexKey);
            }

            return btree.searchRange(startKey, endKey);
        } catch (Exception e) {
            System.err.println("Error performing range search for table: " + tableName + " - " + e.getMessage());
            return result;
        }
    }

    /**
     * Gets all entries from the specified table's index.
     *
     * @param tableName the name of the table
     * @return a map of key-value pairs (key -> filePointer)
     */
    public Map<String, String> getAllEntries(String tableName) {
        Map<String, String> result = new HashMap<>();

        if (tableName == null) {
            return result;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // Try to load index if not in memory
                if (!loadIndex(tableName)) {
                    return result;
                }
                btree = tableIndexes.get(indexKey);
            }

            List<String> allKeys = btree.getAllKeys();
            for (String key : allKeys) {
                String filePointer = btree.search(key);
                if (filePointer != null) {
                    result.put(key, filePointer);
                }
            }

            return result;
        } catch (Exception e) {
            System.err.println("Error getting all entries for table: " + tableName + " - " + e.getMessage());
            return result;
        }
    }

    // MAINTEANCE METHODS

    /**
     * Rebuilds the index for the specified table.
     *
     * @param tableName the name of the table
     * @return true if rebuild was successful, false otherwise
     */
    public boolean rebuildIndex(String tableName) {
        if (tableName == null) {
            return false;
        }

        try {
            // Drop existing index
            dropIndex(tableName);

            // Create new index
            return createIndex(tableName, "default");
        } catch (Exception e) {
            System.err.println("Error rebuilding index for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Validates the consistency of the index for the specified table.
     *
     * @param tableName the name of the table
     * @return true if index is consistent, false otherwise
     */
    public boolean validateIndexConsistency(String tableName) {
        if (tableName == null) {
            return false;
        }

        try {
            String indexKey = tableName;
            BTree btree = tableIndexes.get(indexKey);

            if (btree == null) {
                // Try to load index if not in memory
                if (!loadIndex(tableName)) {
                    return false;
                }
                btree = tableIndexes.get(indexKey);
            }

            return btree.isValid();
        } catch (Exception e) {
            System.err.println("Error validating index consistency for table: " + tableName + " - " + e.getMessage());
            return false;
        }
    }
    
    // HELPER METHODS

    private String getIndexKey(String tableName, String columnName) {
        return tableName + "_" + columnName;
    }

    private void initializeIndexStorage() {
        // Initialize index storage structure if needed
        try {
            // Ensure index storage path exists
            String indexPath = indexStoragePath + "metadata";
            if (!storageProvider.exists(indexPath)) {
                storageProvider.save(indexPath, new HashMap<String, Object>());
            }
        } catch (Exception e) {
            System.err.println("Error initializing index storage: " + e.getMessage());
        }
    }

    private IndexMetadata createIndexMetadata(BTree btree) {
        // Create a simplified metadata representation
        IndexMetadata metadata = new IndexMetadata();
        metadata.order = btree.getOrder();
        metadata.keyCount = btree.getAllKeys().size();
        metadata.allEntries = getAllEntriesFromBTree(btree);
        return metadata;
    }

    private Map<String, String> getAllEntriesFromBTree(BTree btree) {
        Map<String, String> entries = new HashMap<>();
        List<String> allKeys = btree.getAllKeys();

        for (String key : allKeys) {
            String filePointer = btree.search(key);
            if (filePointer != null) {
                entries.put(key, filePointer);
            }
        }

        return entries;
    }

    private BTree reconstructBTreeFromMetadata(IndexMetadata metadata) {
        try {
            BTree btree = new BTree(metadata.order);

            // Rebuild B-Tree from stored entries
            for (Map.Entry<String, String> entry : metadata.allEntries.entrySet()) {
                btree.insert(entry.getKey(), entry.getValue());
            }

            return btree;
        } catch (Exception e) {
            System.err.println("Error reconstructing B-Tree from metadata: " + e.getMessage());
            return null;
        }
    }

    // Getters

    public Map<String, BTree> getTableIndexes() {
        return new HashMap<>(tableIndexes);
    }

    public IStorageProvider getStorageProvider() {
        return storageProvider;
    }

    public String getIndexStoragePath() {
        return indexStoragePath;
    }

    /**
     * metadata class for index persistence.
     */
    public static class IndexMetadata {
        public int order;
        public int keyCount;
        public Map<String, String> allEntries;

        public IndexMetadata() {
            this.allEntries = new HashMap<>();
        }
    }
}
