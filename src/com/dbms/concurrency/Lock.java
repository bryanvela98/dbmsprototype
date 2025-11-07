package com.dbms.concurrency;

import java.util.Date;
import java.util.Objects;

/**
 * Abstract base class for database locks in the concurrency control system.
 * Provides common lock functionality and defines the interface for specific lock types.
 * Author: Bryan Vela
 */
public abstract class Lock {
    
    protected String resourceId;        // Table name or specific record
    protected String transactionId;     // Who owns the lock
    protected Date acquiredTime;
    protected LockType lockType;
    
    /**
     * Enumeration of different lock types for concurrency control.
     */
    public enum LockType {
        READ_LOCK,
        WRITE_LOCK,
        INTENTION_READ,
        INTENTION_WRITE
    }
    
    /**
     * Constructor for creating a lock.
     *
     * @param resourceId    the resource being locked (table name or record ID)
     * @param transactionId the transaction ID that owns this lock
     * @param lockType      the type of lock being acquired
     */
    public Lock(String resourceId, String transactionId, LockType lockType) {
        if (resourceId == null || resourceId.trim().isEmpty()) {
            throw new IllegalArgumentException("Resource ID cannot be null or empty");
        }
        if (transactionId == null || transactionId.trim().isEmpty()) {
            throw new IllegalArgumentException("Transaction ID cannot be null or empty");
        }
        if (lockType == null) {
            throw new IllegalArgumentException("Lock type cannot be null");
        }
        
        this.resourceId = resourceId;
        this.transactionId = transactionId;
        this.lockType = lockType;
        this.acquiredTime = new Date();
    }
    
    // Abstract methods that must be implemented by concrete lock classes
    
    /**
     * Determines if this lock is compatible with another lock.
     * Two locks are compatible if they can be held simultaneously on the same resource.
     *
     * @param otherLock the other lock to check compatibility with
     * @return true if locks are compatible, false otherwise
     */
    public abstract boolean isCompatible(Lock otherLock);
    
    /**
     * Determines if this lock can be upgraded to a new lock type.
     *
     * @param newType the new lock type to upgrade to
     * @return true if upgrade is possible, false otherwise
     */
    public abstract boolean canUpgrade(LockType newType);
    
    /**
     * Creates a new lock with upgraded type.
     * This method should be called only after canUpgrade() returns true.
     *
     * @param newType the new lock type
     * @return a new lock instance with the upgraded type
     * @throws IllegalStateException if upgrade is not possible
     */
    public abstract Lock upgrade(LockType newType);
    
    // Getters
    
    /**
     * Gets the resource ID that this lock protects.
     *
     * @return the resource ID
     */
    public String getResourceId() {
        return resourceId;
    }
    
    /**
     * Gets the transaction ID that owns this lock.
     *
     * @return the transaction ID
     */
    public String getTransactionId() {
        return transactionId;
    }
    
    /**
     * Gets the time when this lock was acquired.
     *
     * @return the acquisition time
     */
    public Date getAcquiredTime() {
        return acquiredTime != null ? new Date(acquiredTime.getTime()) : null;
    }
    
    /**
     * Gets the type of this lock.
     *
     * @return the lock type
     */
    public LockType getLockType() {
        return lockType;
    }
    
    /**
     * Gets the time this lock has been held in milliseconds.
     *
     * @return hold time in milliseconds
     */
    public long getHoldTimeMs() {
        if (acquiredTime == null) {
            return 0;
        }
        return System.currentTimeMillis() - acquiredTime.getTime();
    }
    
    // Utility methods
    
    /**
     * Checks if this lock is owned by the specified transaction.
     *
     * @param transactionId the transaction ID to check
     * @return true if owned by the transaction, false otherwise
     */
    public boolean isOwnedBy(String transactionId) {
        return this.transactionId != null && this.transactionId.equals(transactionId);
    }
    
    /**
     * Checks if this lock has expired based on a timeout.
     *
     * @param timeoutMs the timeout in milliseconds
     * @return true if lock has expired, false otherwise
     */
    public boolean isExpired(long timeoutMs) {
        if (timeoutMs <= 0 || acquiredTime == null) {
            return false;
        }
        return getHoldTimeMs() > timeoutMs;
    }
    
    /**
     * Gets a human-readable description of this lock.
     *
     * @return lock description string
     */
    public String getLockDescription() {
        StringBuilder desc = new StringBuilder();
        desc.append(lockType.name())
            .append(" lock on resource '")
            .append(resourceId)
            .append("' owned by transaction '")
            .append(transactionId)
            .append("'");
        
        if (acquiredTime != null) {
            desc.append(" (held for ")
                .append(getHoldTimeMs())
                .append("ms)");
        }
        
        return desc.toString();
    }
    
    /**
     * Checks if this lock is a read lock (READ_LOCK or INTENTION_READ).
     *
     * @return true if it's a read lock, false otherwise
     */
    public boolean isReadLock() {
        return lockType == LockType.READ_LOCK || lockType == LockType.INTENTION_READ;
    }
    
    /**
     * Checks if this lock is a write lock (WRITE_LOCK or INTENTION_WRITE).
     *
     * @return true if it's a write lock, false otherwise
     */
    public boolean isWriteLock() {
        return lockType == LockType.WRITE_LOCK || lockType == LockType.INTENTION_WRITE;
    }
    
    /**
     * Checks if this lock is an intention lock.
     *
     * @return true if it's an intention lock, false otherwise
     */
    public boolean isIntentionLock() {
        return lockType == LockType.INTENTION_READ || lockType == LockType.INTENTION_WRITE;
    }
    
    /**
     * Gets the lock strength for comparison purposes.
     * Higher numbers indicate stronger locks.
     *
     * @return lock strength value
     */
    public int getLockStrength() {
        switch (lockType) {
            case INTENTION_READ:
                return 1;
            case INTENTION_WRITE:
                return 2;
            case READ_LOCK:
                return 3;
            case WRITE_LOCK:
                return 4;
            default:
                return 0;
        }
    }
    
    /**
     * Checks if this lock can coexist with another lock on the same resource.
     * This is a convenience method that delegates to isCompatible().
     *
     * @param otherLock the other lock
     * @return true if locks can coexist, false otherwise
     */
    public boolean canCoexistWith(Lock otherLock) {
        if (otherLock == null) {
            return true;
        }
        
        // Same transaction can hold multiple locks
        if (isOwnedBy(otherLock.getTransactionId())) {
            return true;
        }
        
        return isCompatible(otherLock);
    }
    
    /**
     * Creates a copy of this lock for a different transaction.
     * This is useful for lock inheritance or delegation scenarios.
     *
     * @param newTransactionId the new transaction ID
     * @return a new lock instance for the new transaction
     */
    public abstract Lock copyForTransaction(String newTransactionId);
    
    /**
     * Validates that the lock is in a consistent state.
     *
     * @return true if lock is valid, false otherwise
     */
    public boolean isValid() {
        return resourceId != null && !resourceId.trim().isEmpty() &&
               transactionId != null && !transactionId.trim().isEmpty() &&
               lockType != null &&
               acquiredTime != null;
    }
    
    /**
     * Gets a short identifier for this lock (useful for logging).
     *
     * @return short lock identifier
     */
    public String getShortId() {
        return String.format("%s-%s-%s", 
            lockType.name().substring(0, 1), 
            resourceId.length() > 10 ? resourceId.substring(0, 10) + "..." : resourceId,
            transactionId.length() > 8 ? transactionId.substring(0, 8) + "..." : transactionId
        );
    }
    
    // Object overrides
    
    /**
     * String representation of this lock.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "Lock{" +
                "resourceId='" + resourceId + '\'' +
                ", transactionId='" + transactionId + '\'' +
                ", lockType=" + lockType +
                ", acquiredTime=" + acquiredTime +
                ", holdTime=" + getHoldTimeMs() + "ms" +
                '}';
    }
    
    /**
     * Checks equality with another object.
     * Two locks are equal if they have the same resource ID, transaction ID, and lock type.
     *
     * @param obj the object to compare with
     * @return true if equal, false otherwise
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        
        Lock lock = (Lock) obj;
        return Objects.equals(resourceId, lock.resourceId) &&
               Objects.equals(transactionId, lock.transactionId) &&
               lockType == lock.lockType;
    }
    
    /**
     * Generates hash code for this lock.
     *
     * @return hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(resourceId, transactionId, lockType);
    }
}