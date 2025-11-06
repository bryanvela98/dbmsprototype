package com.dbms.index;

import java.util.*;

/**
 * B-Tree implementation for indexing operations in the DBMS.
 * Provides efficient insert, search, delete, and range query operations.
 * Author: Bryan Vela
 */
public class BTree {

    private BTreeNode root;
    private int order; // Maximum number of children per node
    private int minKeys; // Minimum keys per node (order/2 - 1)
    private int maxKeys; // Maximum keys per node (order - 1)

    /**
     * Constructor for B-Tree.
     *
     * @param order the maximum number of children per node (recommended: 5)
     */
    public BTree(int order) {
        if (order < 3) {
            throw new IllegalArgumentException("B-Tree order must be at least 3");
        }

        this.order = order;
        this.maxKeys = order - 1;
        this.minKeys = (order / 2) - 1;
        this.root = new BTreeNode(maxKeys, true);
    }

    // PUBLIC OPS

    /**
     * Inserts a key-value pair into the B-Tree.
     *
     * @param key         the key to insert
     * @param filePointer the file pointer associated with the key
     * @return true if insertion was successful, false otherwise
     */
    public boolean insert(String key, String filePointer) {
        if (key == null || filePointer == null) {
            return false;
        }

        try {
            // verify if root is full, split it and create new root
            if (root.isFull()) {
                BTreeNode newRoot = new BTreeNode(maxKeys, false);
                newRoot.addChild(root);
                root.setParent(newRoot);
                splitChild(newRoot, 0);
                root = newRoot;
            }

            insertNonFull(root, key, filePointer);
            return true;
        } catch (Exception e) {
            System.err.println("Error inserting key: " + key + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Searches for a key in the B-Tree.
     *
     * @param key the key to search for
     * @return the file pointer associated with the key, or null if not found
     */
    public String search(String key) {
        if (key == null) {
            return null;
        }

        return searchNode(root, key);
    }

    /**
     * Deletes a key from the B-Tree.
     *
     * @param key the key to delete
     * @return true if deletion was successful, false otherwise
     */
    public boolean delete(String key) {
        if (key == null) {
            return false;
        }

        try {
            boolean deleted = deleteFromNode(root, key);

            // verify if root has no keys and has children, make first child the new root
            if (root.getKeyCount() == 0 && !root.isLeaf()) {
                root = root.getChild(0);
                root.setParent(null);
            }

            return deleted;
        } catch (Exception e) {
            System.err.println("Error deleting key: " + key + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Updates the file pointer for an existing key.
     *
     * @param key            the key to update
     * @param newFilePointer the new file pointer
     * @return true if update was successful, false otherwise
     */
    public boolean update(String key, String newFilePointer) {
        if (key == null || newFilePointer == null) {
            return false;
        }

        // Find and remove the old entry
        if (delete(key)) {
            // Insert with new file pointer
            return insert(key, newFilePointer);
        }

        return false;
    }

    // RANGE OPS.

    /**
     * Searches for all keys within a specified range.
     *
     * @param startKey the start of the range (inclusive)
     * @param endKey   the end of the range (inclusive)
     * @return a list of file pointers for keys in the range
     */
    public List<String> searchRange(String startKey, String endKey) {
        List<String> result = new ArrayList<>();
        if (startKey == null || endKey == null) {
            return result;
        }

        searchRangeHelper(root, startKey, endKey, result);
        return result;
    }

    /**
     * Gets all keys in the B-Tree in sorted order.
     *
     * @return a list of all keys in the tree
     */
    public List<String> getAllKeys() {
        List<String> result = new ArrayList<>();
        getAllKeysHelper(root, result);
        return result;
    }

    // TREE MAINTENANCE OPS

    /**
     * Gets the height of the B-Tree.
     *
     * @return the height of the tree
     */
    public int getHeight() {
        return getHeightHelper(root);
    }

    /**
     * Gets the total number of nodes in the B-Tree.
     *
     * @return the number of nodes in the tree
     */
    public int getNodeCount() {
        return getNodeCountHelper(root);
    }

    /**
     * Validates the B-Tree structure and properties.
     *
     * @return true if the tree is valid, false otherwise
     */
    public boolean isValid() {
        return isValidHelper(root, null, null);
    }

    // INTERNAL OPS
    /**
     * Inserts a key into a non-full node.
     *
     * @param node        the node to insert into
     * @param key         the key to insert
     * @param filePointer the file pointer associated with the key
     */
    private void insertNonFull(BTreeNode node, String key, String filePointer) {
        if (node.isLeaf()) {
            node.addKey(key, filePointer);
        } else {
            // Find the child to descend to
            int i = 0;
            while (i < node.getKeyCount() && key.compareTo(node.getKeys().get(i)) > 0) {
                i++;
            }

            BTreeNode child = node.getChild(i);

            // verify if child is full, split it
            if (child.isFull()) {
                splitChild(node, i);

                // After split, determine which of the two children to descend to
                if (key.compareTo(node.getKeys().get(i)) > 0) {
                    i++;
                }
            }

            insertNonFull(node.getChild(i), key, filePointer);
        }
    }

    /**
     * Splits a full child node.
     *
     * @param parent the parent node
     * @param index  the index of the child to split
     */
    private void splitChild(BTreeNode parent, int index) {
        BTreeNode fullChild = parent.getChild(index);
        BTreeNode newChild = fullChild.splitNode();

        // Get the middle key to promote to parent
        int midIndex = maxKeys / 2;
        String promotedKey = fullChild.getKeys().get(midIndex);
        String promotedPointer = fullChild.getFilePointers().get(midIndex);

        // Remove the promoted key from the child
        fullChild.removeKey(promotedKey);

        // Add the promoted key to parent
        parent.addKey(promotedKey, promotedPointer);

        // Add the new child to parent
        parent.getChildren().add(index + 1, newChild);
        newChild.setParent(parent);
    }

    /**
     * Searches for a key in a specific node and its subtree.
     *
     * @param node the node to search in
     * @param key  the key to search for
     * @return the file pointer if found, null otherwise
     */
    private String searchNode(BTreeNode node, String key) {
        if (node == null) {
            return null;
        }

        int i = 0;
        List<String> keys = node.getKeys();

        // Find the first key greater than or equal to the search key
        while (i < keys.size() && key.compareTo(keys.get(i)) > 0) {
            i++;
        }

        // If we found an exact match
        if (i < keys.size() && key.equals(keys.get(i))) {
            return node.getFilePointers().get(i);
        }

        // If this is a leaf node and we didn't find the key
        if (node.isLeaf()) {
            return null;
        }

        // Recursively search the appropriate child
        return searchNode(node.getChild(i), key);
    }

    /**
     * Deletes a key from a node.
     *
     * @param node the node to delete from
     * @param key  the key to delete
     * @return true if deletion was successful, false otherwise
     */
    private boolean deleteFromNode(BTreeNode node, String key) {
        int keyIndex = node.findKey(key);

        if (keyIndex != -1) {
            // Key found in this node
            if (node.isLeaf()) {
                // Simple case: remove from leaf
                node.removeKey(key);
                return true;
            } else {
                // Complex case: remove from internal node
                // For simplicity, replace with predecessor and delete predecessor
                BTreeNode predecessorNode = node.getChild(keyIndex);
                while (!predecessorNode.isLeaf()) {
                    predecessorNode = predecessorNode.getChild(predecessorNode.getKeyCount());
                }

                // Get predecessor key and pointer
                List<String> predKeys = predecessorNode.getKeys();
                List<String> predPointers = predecessorNode.getFilePointers();
                String predKey = predKeys.get(predKeys.size() - 1);
                String predPointer = predPointers.get(predPointers.size() - 1);

                // Replace current key with predecessor
                node.removeKey(key);
                node.addKey(predKey, predPointer);

                // Delete predecessor from its leaf
                return deleteFromNode(predecessorNode, predKey);
            }
        } else if (!node.isLeaf()) {
            // Key not in this node, find appropriate child
            int i = 0;
            while (i < node.getKeyCount() && key.compareTo(node.getKeys().get(i)) > 0) {
                i++;
            }

            return deleteFromNode(node.getChild(i), key);
        }

        return false; // Key not found
    }

    // Helper methods for range operations and tree properties

    private void searchRangeHelper(BTreeNode node, String startKey, String endKey, List<String> result) {
        if (node == null) {
            return;
        }

        List<String> keys = node.getKeys();
        List<String> pointers = node.getFilePointers();

        for (int i = 0; i < keys.size(); i++) {
            String currentKey = keys.get(i);

            // If current key is in range, add it
            if (currentKey.compareTo(startKey) >= 0 && currentKey.compareTo(endKey) <= 0) {
                result.add(pointers.get(i));
            }

            // Recursively search left child if not leaf
            if (!node.isLeaf() && currentKey.compareTo(startKey) > 0) {
                searchRangeHelper(node.getChild(i), startKey, endKey, result);
            }
        }

        // Search rightmost child if not leaf
        if (!node.isLeaf()) {
            searchRangeHelper(node.getChild(keys.size()), startKey, endKey, result);
        }
    }

    private void getAllKeysHelper(BTreeNode node, List<String> result) {
        if (node == null) {
            return;
        }

        List<String> keys = node.getKeys();

        for (int i = 0; i < keys.size(); i++) {
            // Visit left child first if not leaf
            if (!node.isLeaf()) {
                getAllKeysHelper(node.getChild(i), result);
            }

            // Add current key
            result.add(keys.get(i));
        }

        // Visit rightmost child if not leaf
        if (!node.isLeaf()) {
            getAllKeysHelper(node.getChild(keys.size()), result);
        }
    }

    private int getHeightHelper(BTreeNode node) {
        if (node == null || node.isLeaf()) {
            return 1;
        }

        return 1 + getHeightHelper(node.getChild(0));
    }

    private int getNodeCountHelper(BTreeNode node) {
        if (node == null) {
            return 0;
        }

        int count = 1;
        if (!node.isLeaf()) {
            for (int i = 0; i < node.getChildren().size(); i++) {
                count += getNodeCountHelper(node.getChild(i));
            }
        }

        return count;
    }

    private boolean isValidHelper(BTreeNode node, String minKey, String maxKey) {
        if (node == null) {
            return true;
        }

        List<String> keys = node.getKeys();

        // Check key count constraints
        if (node != root && keys.size() < minKeys) {
            return false;
        }

        if (keys.size() > maxKeys) {
            return false;
        }

        // Check key ordering
        for (int i = 0; i < keys.size() - 1; i++) {
            if (keys.get(i).compareTo(keys.get(i + 1)) >= 0) {
                return false;
            }
        }

        // Check range constraints
        if (minKey != null && !keys.isEmpty() && keys.get(0).compareTo(minKey) < 0) {
            return false;
        }

        if (maxKey != null && !keys.isEmpty() && keys.get(keys.size() - 1).compareTo(maxKey) > 0) {
            return false;
        }

        // Recursively validate children
        if (!node.isLeaf()) {
            for (int i = 0; i < node.getChildren().size(); i++) {
                String childMinKey = (i == 0) ? minKey : keys.get(i - 1);
                String childMaxKey = (i == keys.size()) ? maxKey : keys.get(i);

                if (!isValidHelper(node.getChild(i), childMinKey, childMaxKey)) {
                    return false;
                }
            }
        }

        return true;
    }

    // Getter methods

    public BTreeNode getRoot() {
        return root;
    }

    public int getOrder() {
        return order;
    }

    public int getMinKeys() {
        return minKeys;
    }

    public int getMaxKeys() {
        return maxKeys;
    }
}
