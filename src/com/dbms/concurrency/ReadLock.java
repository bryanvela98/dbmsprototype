package com.dbms.concurrency;

import java.util.*;

/**
 * Concrete implementation of a read lock for shared access to database
 * resources.
 * Multiple read locks can be held simultaneously on the same resource.
 * Author: Bryan Vela
 */
public class ReadLock extends Lock {

    private final Set<String> sharedWith;

    /**
     * Constructor for creating a read lock.
     *
     * @param resourceId    the resource being locked (table name or record ID)
     * @param transactionId the transaction ID that owns this lock
     */
    public ReadLock(String resourceId, String transactionId) {
        super(resourceId, transactionId, LockType.READ_LOCK);
        this.sharedWith = new HashSet<>();
    }

    // Override abstract methods

    /**
     * Determines if this read lock is compatible with another lock.
     * Read locks are compatible with other read locks but not with write locks.
     *
     * @param otherLock the other lock to check compatibility with
     * @return true if locks are compatible, false otherwise
     */
    @Override
    public boolean isCompatible(Lock otherLock) {
        if (otherLock == null) {
            return true;
        }

        // Read locks are compatible with other read locks and intention read locks
        return otherLock.getLockType() == LockType.READ_LOCK ||
                otherLock.getLockType() == LockType.INTENTION_READ;
    }

    /**
     * Determines if this read lock can be upgraded to a new lock type.
     * Can upgrade to write lock only if this is the only read lock holder.
     *
     * @param newType the new lock type to upgrade to
     * @return true if upgrade is possible, false otherwise
     */
    @Override
    public boolean canUpgrade(LockType newType) {
        if (newType == null) {
            return false;
        }

        // Can upgrade to write lock only if this is the only read lock
        if (newType == LockType.WRITE_LOCK) {
            return sharedWith.isEmpty();
        }

        // Can upgrade to intention write lock more easily
        if (newType == LockType.INTENTION_WRITE) {
            return true;
        }

        // Cannot upgrade to same type or intention read (downgrade)
        return false;
    }

    /**
     * Creates a new lock with upgraded type.
     * Only allows upgrade to write lock if no other transactions share this lock.
     *
     * @param newType the new lock type
     * @return a new lock instance with the upgraded type
     * @throws IllegalStateException if upgrade is not possible
     */
    @Override
    public Lock upgrade(LockType newType) {
        if (!canUpgrade(newType)) {
            throw new IllegalStateException(
                    String.format("Cannot upgrade %s to %s. Shared with %d other transactions.",
                            lockType, newType, sharedWith.size()));
        }

        switch (newType) {
            case WRITE_LOCK:
                return new WriteLock(resourceId, transactionId);
            case INTENTION_WRITE:
                return new IntentionWriteLock(resourceId, transactionId);
            default:
                throw new IllegalArgumentException("Unsupported upgrade type: " + newType);
        }
    }

    /**
     * Creates a copy of this read lock for a different transaction.
     *
     * @param newTransactionId the new transaction ID
     * @return a new ReadLock instance for the new transaction
     */
    @Override
    public Lock copyForTransaction(String newTransactionId) {
        if (newTransactionId == null || newTransactionId.trim().isEmpty()) {
            throw new IllegalArgumentException("New transaction ID cannot be null or empty");
        }

        ReadLock newLock = new ReadLock(resourceId, newTransactionId);
        // Copy the shared transaction list (excluding the original owner)
        newLock.sharedWith.addAll(this.sharedWith);
        newLock.sharedWith.add(this.transactionId); // Add original owner to shared list

        return newLock;
    }

    // Read lock specific methods

    /**
     * Adds a transaction to the shared access list.
     * This allows multiple transactions to hold read locks on the same resource.
     *
     * @param transactionId the transaction ID to add to shared access
     */
    public void addSharedTransaction(String transactionId) {
        if (transactionId == null || transactionId.trim().isEmpty()) {
            throw new IllegalArgumentException("Transaction ID cannot be null or empty");
        }

        // Don't add the owner to the shared list
        if (!this.transactionId.equals(transactionId)) {
            sharedWith.add(transactionId);
        }
    }

    /**
     * Removes a transaction from the shared access list.
     *
     * @param transactionId the transaction ID to remove from shared access
     */
    public void removeSharedTransaction(String transactionId) {
        if (transactionId != null) {
            sharedWith.remove(transactionId);
        }
    }

    /**
     * Gets a copy of the set of transactions sharing this read lock.
     *
     * @return set of transaction IDs sharing this lock
     */
    public Set<String> getSharedTransactions() {
        return new HashSet<>(sharedWith);
    }

    /**
     * Checks if this read lock is shared with a specific transaction.
     *
     * @param transactionId the transaction ID to check
     * @return true if the lock is shared with the transaction, false otherwise
     */
    public boolean isSharedWith(String transactionId) {
        if (transactionId == null) {
            return false;
        }

        // Check if it's the owner or in the shared list
        return this.transactionId.equals(transactionId) || sharedWith.contains(transactionId);
    }

    /**
     * Gets the total number of transactions holding this read lock.
     * This includes the owner plus all shared transactions.
     *
     * @return total number of lock holders
     */
    public int getTotalHolders() {
        return 1 + sharedWith.size(); // Owner + shared transactions
    }

    /**
     * Gets all transaction IDs that have access to this read lock.
     * This includes both the owner and shared transactions.
     *
     * @return set of all transaction IDs with access to this lock
     */
    public Set<String> getAllHolders() {
        Set<String> allHolders = new HashSet<>(sharedWith);
        allHolders.add(transactionId); // Add owner
        return allHolders;
    }

    /**
     * Checks if this is an exclusive read lock (not shared with any other
     * transactions).
     *
     * @return true if lock is exclusive, false if shared
     */
    public boolean isExclusive() {
        return sharedWith.isEmpty();
    }

    /**
     * Merges another read lock into this one.
     * This is used when combining read locks on the same resource.
     *
     * @param otherReadLock the other read lock to merge
     * @throws IllegalArgumentException if locks are for different resources
     */
    public void mergeWith(ReadLock otherReadLock) {
        if (otherReadLock == null) {
            return;
        }

        if (!resourceId.equals(otherReadLock.getResourceId())) {
            throw new IllegalArgumentException(
                    "Cannot merge read locks for different resources: " +
                            resourceId + " vs " + otherReadLock.getResourceId());
        }

        // Add the other lock's owner and shared transactions
        addSharedTransaction(otherReadLock.getTransactionId());
        for (String txnId : otherReadLock.getSharedTransactions()) {
            addSharedTransaction(txnId);
        }
    }

    /**
     * Checks if this read lock can be safely released.
     * A read lock can be released if there are other transactions still holding it.
     *
     * @return true if lock can be released without affecting other holders
     */
    public boolean canBeReleased() {
        return !sharedWith.isEmpty(); // Other transactions still hold the lock
    }

    /**
     * Creates a new read lock without the specified transaction.
     * This is used when a transaction releases its part of a shared read lock.
     *
     * @param transactionToRemove the transaction ID to remove
     * @return a new ReadLock without the specified transaction, or null if it would
     *         be empty
     */
    public ReadLock withoutTransaction(String transactionToRemove) {
        if (transactionToRemove == null) {
            return this;
        }

        // If removing the owner
        if (this.transactionId.equals(transactionToRemove)) {
            if (sharedWith.isEmpty()) {
                return null; // No one left to hold the lock
            } else {
                // Transfer ownership to one of the shared transactions
                Iterator<String> iterator = sharedWith.iterator();
                String newOwner = iterator.next();

                ReadLock newLock = new ReadLock(resourceId, newOwner);
                // Add remaining shared transactions
                for (String txnId : sharedWith) {
                    if (!txnId.equals(newOwner)) {
                        newLock.addSharedTransaction(txnId);
                    }
                }
                return newLock;
            }
        } else {
            // Removing a shared transaction
            ReadLock newLock = new ReadLock(resourceId, transactionId);
            for (String txnId : sharedWith) {
                if (!txnId.equals(transactionToRemove)) {
                    newLock.addSharedTransaction(txnId);
                }
            }
            return newLock;
        }
    }

    // Enhanced utility methods

    /**
     * Gets an enhanced description of this read lock including shared information.
     *
     * @return detailed lock description string
     */
    @Override
    public String getLockDescription() {
        StringBuilder desc = new StringBuilder(super.getLockDescription());

        if (!sharedWith.isEmpty()) {
            desc.append(" [shared with ").append(sharedWith.size()).append(" others: ");
            desc.append(String.join(", ", sharedWith)).append("]");
        } else {
            desc.append(" [exclusive]");
        }

        return desc.toString();
    }

    /**
     * String representation of this read lock with sharing information.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "ReadLock{" +
                "resourceId='" + resourceId + '\'' +
                ", transactionId='" + transactionId + '\'' +
                ", acquiredTime=" + acquiredTime +
                ", holdTime=" + getHoldTimeMs() + "ms" +
                ", sharedWith=" + sharedWith.size() + " others" +
                ", totalHolders=" + getTotalHolders() +
                '}';
    }

    /**
     * Enhanced equality check that considers shared transactions.
     *
     * @param obj the object to compare with
     * @return true if equal, false otherwise
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (!super.equals(obj))
            return false;
        if (getClass() != obj.getClass())
            return false;

        ReadLock readLock = (ReadLock) obj;
        return Objects.equals(sharedWith, readLock.sharedWith);
    }

    /**
     * Enhanced hash code that includes shared transaction information.
     *
     * @return hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), sharedWith);
    }
}