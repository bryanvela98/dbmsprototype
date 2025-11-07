package com.dbms.concurrency;

/**
 * Concrete implementation of an intention read lock.
 * Intention locks are used in hierarchical locking to indicate
 * the intention to acquire read locks on child resources.
 * Author: Bryan Vela
 */
public class IntentionReadLock extends Lock {

    /**
     * Constructor for creating an intention read lock.
     *
     * @param resourceId    the resource being locked (table name or record ID)
     * @param transactionId the transaction ID that owns this lock
     */
    public IntentionReadLock(String resourceId, String transactionId) {
        super(resourceId, transactionId, LockType.INTENTION_READ);
    }

    /**
     * Determines if this intention read lock is compatible with another lock.
     * Intention read locks are compatible with read locks and other intention
     * locks.
     *
     * @param otherLock the other lock to check compatibility with
     * @return true if locks are compatible, false otherwise
     */
    @Override
    public boolean isCompatible(Lock otherLock) {
        if (otherLock == null) {
            return true;
        }

        // Intention read locks are compatible with read locks and other intention locks
        return otherLock.getLockType() == LockType.READ_LOCK ||
                otherLock.getLockType() == LockType.INTENTION_READ ||
                otherLock.getLockType() == LockType.INTENTION_WRITE;
    }

    /**
     * Determines if this intention read lock can be upgraded.
     *
     * @param newType the new lock type to upgrade to
     * @return true if upgrade is possible, false otherwise
     */
    @Override
    public boolean canUpgrade(LockType newType) {
        if (newType == null) {
            return false;
        }

        // Can upgrade to read lock or intention write lock
        return newType == LockType.READ_LOCK ||
                newType == LockType.INTENTION_WRITE ||
                newType == LockType.WRITE_LOCK;
    }

    /**
     * Creates a new lock with upgraded type.
     *
     * @param newType the new lock type
     * @return a new lock instance with the upgraded type
     * @throws IllegalStateException if upgrade is not possible
     */
    @Override
    public Lock upgrade(LockType newType) {
        if (!canUpgrade(newType)) {
            throw new IllegalStateException("Cannot upgrade intention read lock to " + newType);
        }

        switch (newType) {
            case READ_LOCK:
                return new ReadLock(resourceId, transactionId);
            case INTENTION_WRITE:
                return new IntentionWriteLock(resourceId, transactionId);
            case WRITE_LOCK:
                return new WriteLock(resourceId, transactionId);
            default:
                throw new IllegalArgumentException("Unsupported upgrade type: " + newType);
        }
    }

    /**
     * Creates a copy of this intention read lock for a different transaction.
     *
     * @param newTransactionId the new transaction ID
     * @return a new IntentionReadLock instance for the new transaction
     */
    @Override
    public Lock copyForTransaction(String newTransactionId) {
        if (newTransactionId == null || newTransactionId.trim().isEmpty()) {
            throw new IllegalArgumentException("New transaction ID cannot be null or empty");
        }

        return new IntentionReadLock(resourceId, newTransactionId);
    }

    /**
     * String representation of this intention read lock.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "IntentionReadLock{" +
                "resourceId='" + resourceId + '\'' +
                ", transactionId='" + transactionId + '\'' +
                ", acquiredTime=" + acquiredTime +
                ", holdTime=" + getHoldTimeMs() + "ms" +
                '}';
    }
}
