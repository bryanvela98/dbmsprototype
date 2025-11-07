package com.dbms.concurrency;

/**
 * Concrete implementation of an intention write lock.
 * Intention locks are used in hierarchical locking to indicate
 * the intention to acquire write locks on child resources.
 * Author: Bryan Vela
 */
public class IntentionWriteLock extends Lock {

    /**
     * Constructor for creating an intention write lock.
     *
     * @param resourceId    the resource being locked (table name or record ID)
     * @param transactionId the transaction ID that owns this lock
     */
    public IntentionWriteLock(String resourceId, String transactionId) {
        super(resourceId, transactionId, LockType.INTENTION_WRITE);
    }

    /**
     * Determines if this intention write lock is compatible with another lock.
     * Intention write locks are compatible with intention locks but not with
     * exclusive locks.
     *
     * @param otherLock the other lock to check compatibility with
     * @return true if locks are compatible, false otherwise
     */
    @Override
    public boolean isCompatible(Lock otherLock) {
        if (otherLock == null) {
            return true;
        }

        // Intention write locks are compatible with intention locks only
        return otherLock.getLockType() == LockType.INTENTION_READ ||
                otherLock.getLockType() == LockType.INTENTION_WRITE;
    }

    /**
     * Determines if this intention write lock can be upgraded.
     *
     * @param newType the new lock type to upgrade to
     * @return true if upgrade is possible, false otherwise
     */
    @Override
    public boolean canUpgrade(LockType newType) {
        if (newType == null) {
            return false;
        }

        // Can upgrade to write lock
        return newType == LockType.WRITE_LOCK;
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
            throw new IllegalStateException("Cannot upgrade intention write lock to " + newType);
        }

        switch (newType) {
            case WRITE_LOCK:
                return new WriteLock(resourceId, transactionId);
            default:
                throw new IllegalArgumentException("Unsupported upgrade type: " + newType);
        }
    }

    /**
     * Creates a copy of this intention write lock for a different transaction.
     *
     * @param newTransactionId the new transaction ID
     * @return a new IntentionWriteLock instance for the new transaction
     */
    @Override
    public Lock copyForTransaction(String newTransactionId) {
        if (newTransactionId == null || newTransactionId.trim().isEmpty()) {
            throw new IllegalArgumentException("New transaction ID cannot be null or empty");
        }

        return new IntentionWriteLock(resourceId, newTransactionId);
    }

    /**
     * String representation of this intention write lock.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "IntentionWriteLock{" +
                "resourceId='" + resourceId + '\'' +
                ", transactionId='" + transactionId + '\'' +
                ", acquiredTime=" + acquiredTime +
                ", holdTime=" + getHoldTimeMs() + "ms" +
                '}';
    }
}
