package com.dbms.index;

import java.util.*;

/**
 * B-Tree Node implementation for indexing operations.
 * Uses Order 5 (max 4 keys per node) for balanced performance.
 * Author: Bryan Vela
 */

public class BTreeNode {

    private boolean isLeaf;
    private List<String> keys; // The indexed values
    private List<String> filePointers; // Points to data location (file offset or record ID)
    private List<BTreeNode> children; // Child nodes (for internal nodes)
    private BTreeNode parent; // Parent reference
    private int maxKeys; // Usually odd number (3, 5, 7...)

    /**
     * Constructor for B-Tree Node.
     *
     * @param maxKeys the maximum number of keys this node can hold
     * @param isLeaf  true if this is a leaf node, false if internal node
     */
    public BTreeNode(int maxKeys, boolean isLeaf) {
        this.maxKeys = maxKeys;
        this.isLeaf = isLeaf;
        this.keys = new ArrayList<>();
        this.filePointers = new ArrayList<>();
        this.children = new ArrayList<>();
        this.parent = null;
    }

    // Core operations

    /**
     * Checks if the node is full (has reached maximum key capacity).
     *
     * @return true if the node is full, false otherwise
     */
    public boolean isFull() {
        return keys.size() >= maxKeys;
    }

    /**
     * Adds a key-value pair to the node in sorted order.
     *
     * @param key         the key to add
     * @param filePointer the file pointer associated with the key
     */
    public void addKey(String key, String filePointer) {
        if (key == null || filePointer == null) {
            throw new IllegalArgumentException("Key and filePointer cannot be null");
        }

        // finding the correct position to insert the key (maintain sorted order)
        int insertIndex = 0;
        while (insertIndex < keys.size() && keys.get(insertIndex).compareTo(key) < 0) {
            insertIndex++;
        }

        // insert key and filePointer at the found position
        keys.add(insertIndex, key);
        filePointers.add(insertIndex, filePointer);
    }

    /**
     * Removes a key from the node and returns its associated file pointer.
     *
     * @param key the key to remove
     * @return the file pointer associated with the removed key, or null if key not
     *         found
     */
    public String removeKey(String key) {
        int keyIndex = findKey(key);
        if (keyIndex == -1) {
            return null;
        }

        keys.remove(keyIndex);
        return filePointers.remove(keyIndex);
    }

    /**
     * Finds the index of a key in the node.
     *
     * @param key the key to find
     * @return the index of the key, or -1 if not found
     */
    public int findKey(String key) {
        if (key == null) {
            return -1;
        }

        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i).equals(key)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Splits a full node into two nodes.
     * The middle key is promoted to the parent.
     *
     * @return the new right node created from the split
     */
    public BTreeNode splitNode() {
        if (!isFull()) {
            throw new IllegalStateException("Cannot split a non-full node");
        }

        int midIndex = maxKeys / 2;
        BTreeNode rightNode = new BTreeNode(maxKeys, isLeaf);
        rightNode.parent = this.parent;

        // move keys and file pointers from mid+1 to end to the new node
        for (int i = midIndex + 1; i < keys.size(); i++) {
            rightNode.keys.add(keys.get(i));
            rightNode.filePointers.add(filePointers.get(i));
        }

        // verify if not a leaf, move children as well
        if (!isLeaf && children.size() > midIndex + 1) {
            for (int i = midIndex + 1; i < children.size(); i++) {
                rightNode.children.add(children.get(i));
                children.get(i).parent = rightNode;
            }
            // Remove moved children from current node
            children.subList(midIndex + 1, children.size()).clear();
        }

        // Remove moved keys and file pointers from current node
        keys.subList(midIndex + 1, keys.size()).clear();
        filePointers.subList(midIndex + 1, filePointers.size()).clear();

        return rightNode;
    }

    /**
     * Merges this node with a sibling node.
     *
     * @param sibling the sibling node to merge with
     */
    public void mergeWithSibling(BTreeNode sibling) {
        if (sibling == null || sibling.parent != this.parent) {
            throw new IllegalArgumentException("Invalid sibling for merge operation");
        }

        // Add all keys and file pointers from sibling
        keys.addAll(sibling.keys);
        filePointers.addAll(sibling.filePointers);

        // verify if not leaf nodes, merge children as well
        if (!isLeaf) {
            for (BTreeNode child : sibling.children) {
                child.parent = this;
                children.add(child);
            }
        }

        // Sort the merged keys and corresponding file pointers
        sortKeysAndPointers();

        // Clearing sibling node
        sibling.keys.clear();
        sibling.filePointers.clear();
        sibling.children.clear();
    }

    // NAVIGATION METHODS

    /**
     * Gets the child node at the specified index.
     *
     * @param index the index of the child
     * @return the child node at the specified index
     * @throws IndexOutOfBoundsException if index is invalid
     */
    public BTreeNode getChild(int index) {
        if (isLeaf) {
            throw new IllegalStateException("Leaf nodes do not have children");
        }

        if (index < 0 || index >= children.size()) {
            throw new IndexOutOfBoundsException("Child index out of bounds: " + index);
        }

        return children.get(index);
    }

    /**
     * Adds a child node to this node.
     *
     * @param child the child node to add
     */
    public void addChild(BTreeNode child) {
        if (isLeaf) {
            throw new IllegalStateException("Cannot add child to leaf node");
        }

        if (child == null) {
            throw new IllegalArgumentException("Child node cannot be null");
        }

        child.parent = this;
        children.add(child);
    }

    /**
     * Removes and returns the child node at the specified index.
     *
     * @param index the index of the child to remove
     * @return the removed child node
     * @throws IndexOutOfBoundsException if index is invalid
     */
    public BTreeNode removeChild(int index) {
        if (isLeaf) {
            throw new IllegalStateException("Leaf nodes do not have children");
        }

        if (index < 0 || index >= children.size()) {
            throw new IndexOutOfBoundsException("Child index out of bounds: " + index);
        }

        BTreeNode removedChild = children.remove(index);
        removedChild.parent = null;
        return removedChild;
    }

    // UTILITY METHODS

    /**
     * Sorts keys and maintains corresponding file pointer order.
     */
    private void sortKeysAndPointers() {
        // PAIR of Sorting
        List<KeyPointerPair> pairs = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            pairs.add(new KeyPointerPair(keys.get(i), filePointers.get(i)));
        }

        // Sort pairs by key
        pairs.sort(Comparator.comparing(pair -> pair.key));

        // update lists
        keys.clear();
        filePointers.clear();
        for (KeyPointerPair pair : pairs) {
            keys.add(pair.key);
            filePointers.add(pair.filePointer);
        }
    }

    // Getters and setters

    public boolean isLeaf() {
        return isLeaf;
    }

    public void setLeaf(boolean isLeaf) {
        this.isLeaf = isLeaf;
    }

    public List<String> getKeys() {
        return new ArrayList<>(keys);
    }

    public List<String> getFilePointers() {
        return new ArrayList<>(filePointers);
    }

    public List<BTreeNode> getChildren() {
        return new ArrayList<>(children);
    }

    public BTreeNode getParent() {
        return parent;
    }

    public void setParent(BTreeNode parent) {
        this.parent = parent;
    }

    public int getMaxKeys() {
        return maxKeys;
    }

    public int getKeyCount() {
        return keys.size();
    }

    /**
     * Helper class to maintain key-pointer pairs during sorting.
     */
    private static class KeyPointerPair {
        final String key;
        final String filePointer;

        KeyPointerPair(String key, String filePointer) {
            this.key = key;
            this.filePointer = filePointer;
        }
    }

    @Override
    public String toString() {
        return "BTreeNode{" +
                "isLeaf=" + isLeaf +
                ", keys=" + keys +
                ", keyCount=" + keys.size() +
                ", maxKeys=" + maxKeys +
                '}';
    }
}
