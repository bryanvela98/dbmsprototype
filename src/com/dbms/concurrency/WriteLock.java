package com.dbms.concurrency;

/**
 * Concrete implementation of a write lock for exclusive access to database
 * resources.
 * Write locks provide exclusive access and are not compatible with any other
 * locks.
 * Author: Bryan Vela
 */
public class WriteLock extends Lock {

    private boolean isExclusive;

    /**
     * Constructor for creating a write lock.
     * Write locks are exclusive by default.
     *
     * @param resourceId    the resource being locked (table name or record ID)
     * @param transactionId the transaction ID that owns this lock
     */
    public WriteLock(String resourceId, String transactionId) {
        super(resourceId, transactionId, LockType.WRITE_LOCK);
        this.isExclusive = true; // Write locks are always exclusive
    }

    // Override abstract methods

    /**
     * Determines if this write lock is compatible with another lock.
     * Write locks are NOT compatible with any other locks.
     *
     * @param otherLock the other lock to check compatibility with
     * @return false - write locks are never compatible with other locks
     */
    @Override
    public boolean isCompatible(Lock otherLock) {
        // Write locks are NOT compatible with any other locks
        // This ensures exclusive access to the resource
        return false;
    }

    /**
     * Determines if this write lock can be upgraded to a new lock type.
     * Write lock is already the highest level, so no upgrades are possible.
     *
     * @param newType the new lock type to upgrade to
     * @return false - write locks cannot be upgraded
     */
    @Override
    public boolean canUpgrade(LockType newType) {
        // Write lock is already the highest level of locking
        // No upgrades are possible or necessary
        return false;
    }

    /**
     * Attempts to upgrade this write lock to a new type.
     * Since write locks are already the highest level, this always throws an
     * exception.
     *
     * @param newType the new lock type
     * @return never returns - always throws exception
     * @throws UnsupportedOperationException always thrown since write locks cannot
     *                                       be upgraded
     */
    @Override
    public Lock upgrade(LockType newType) {
        throw new UnsupportedOperationException(
                String.format("Write lock cannot be upgraded to %s - already at maximum lock level",
                        newType));
    }

    /**
     * Creates a copy of this write lock for a different transaction.
     * This is typically not allowed since write locks are exclusive,
     * but provided for completeness.
     *
     * @param newTransactionId the new transaction ID
     * @return a new WriteLock instance for the new transaction
     * @throws IllegalStateException if the lock is exclusive (which it always is)
     */
    @Override
    public Lock copyForTransaction(String newTransactionId) {
        if (isExclusive) {
            throw new IllegalStateException(
                    "Cannot copy exclusive write lock to another transaction");
        }

        // This code should never be reached since write locks are always exclusive
        return new WriteLock(resourceId, newTransactionId);
    }

    // Write lock specific methods

    /**
     * Checks if this write lock is exclusive.
     * Write locks are always exclusive by design.
     *
     * @return true - write locks are always exclusive
     */
    public boolean isExclusive() {
        return isExclusive;
    }

    /**
     * Sets the exclusive flag for this write lock.
     * Note: Write locks should always be exclusive, so setting this to false
     * is not recommended and may lead to inconsistent behavior.
     *
     * @param exclusive the exclusive flag (should always be true for write locks)
     */
    public void setExclusive(boolean exclusive) {
        if (!exclusive) {
            System.err.println("Warning: Setting write lock to non-exclusive may cause data inconsistency");
        }
        this.isExclusive = exclusive;
    }

    /**
     * Checks if this write lock can be downgraded to a read lock.
     * This is typically safe since exclusive write access can be reduced to shared
     * read access.
     *
     * @return true if downgrade is possible, false otherwise
     */
    public boolean canDowngradeToRead() {
        return true; // Write locks can always be downgraded to read locks
    }

    /**
     * Downgrades this write lock to a read lock.
     * This allows other transactions to acquire read locks on the same resource.
     *
     * @return a new ReadLock for the same resource and transaction
     */
    public ReadLock downgradeToRead() {
        return new ReadLock(resourceId, transactionId);
    }

    /**
     * Checks if this write lock can be downgraded to an intention lock.
     *
     * @param intentionType the type of intention lock (INTENTION_READ or
     *                      INTENTION_WRITE)
     * @return true if downgrade is possible, false otherwise
     */
    public boolean canDowngradeToIntention(LockType intentionType) {
        return intentionType == LockType.INTENTION_READ ||
                intentionType == LockType.INTENTION_WRITE;
    }

    /**
     * Downgrades this write lock to an intention lock.
     *
     * @param intentionType the type of intention lock to downgrade to
     * @return a new intention lock for the same resource and transaction
     * @throws IllegalArgumentException if intentionType is not an intention lock
     *                                  type
     */
    public Lock downgradeToIntention(LockType intentionType) {
        if (!canDowngradeToIntention(intentionType)) {
            throw new IllegalArgumentException(
                    "Cannot downgrade write lock to " + intentionType);
        }

        switch (intentionType) {
            case INTENTION_READ:
                return new IntentionReadLock(resourceId, transactionId);
            case INTENTION_WRITE:
                return new IntentionWriteLock(resourceId, transactionId);
            default:
                throw new IllegalArgumentException("Invalid intention lock type: " + intentionType);
        }
    }

    /**
     * Validates that this write lock is properly configured.
     * Write locks should always be exclusive.
     *
     * @return true if lock is valid, false otherwise
     */
    @Override
    public boolean isValid() {
        return super.isValid() && isExclusive;
    }

    /**
     * Gets the lock strength for this write lock.
     * Write locks have maximum strength.
     *
     * @return maximum lock strength value
     */
    @Override
    public int getLockStrength() {
        return 100; // Maximum strength for write locks
    }

    /**
     * Checks if this write lock blocks another lock.
     * Write locks block all other locks.
     *
     * @param otherLock the other lock to check
     * @return true if this lock blocks the other lock, false otherwise
     */
    public boolean blocks(Lock otherLock) {
        if (otherLock == null) {
            return false;
        }

        // Same transaction's locks don't block each other
        if (isOwnedBy(otherLock.getTransactionId())) {
            return false;
        }

        // Write locks block all other locks from different transactions
        return true;
    }

    /**
     * Gets the priority of this write lock for deadlock resolution.
     * Write locks typically have high priority since they're exclusive.
     *
     * @return lock priority value (higher = more priority)
     */
    public int getPriority() {
        return 90; // High priority for write locks
    }

    /**
     * Checks if this write lock is compatible with a specific operation type.
     *
     * @param operationType the type of operation ("READ", "WRITE", "UPDATE",
     *                      "DELETE")
     * @return true if operation is compatible, false otherwise
     */
    public boolean isCompatibleWithOperation(String operationType) {
        if (operationType == null) {
            return false;
        }

        // Write locks are only compatible with operations from the same transaction
        // This method would need transaction context to properly validate
        return true; // Simplified - assumes caller has verified transaction ownership
    }

    // Enhanced utility methods

    /**
     * Gets an enhanced description of this write lock.
     *
     * @return detailed lock description string
     */
    @Override
    public String getLockDescription() {
        StringBuilder desc = new StringBuilder(super.getLockDescription());
        desc.append(" [EXCLUSIVE]");

        if (!isExclusive) {
            desc.append(" [WARNING: Non-exclusive write lock!]");
        }

        return desc.toString();
    }

    /**
     * String representation of this write lock.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "WriteLock{" +
                "resourceId='" + resourceId + '\'' +
                ", transactionId='" + transactionId + '\'' +
                ", acquiredTime=" + acquiredTime +
                ", holdTime=" + getHoldTimeMs() + "ms" +
                ", isExclusive=" + isExclusive +
                '}';
    }

    /**
     * Enhanced equality check for write locks.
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

        WriteLock writeLock = (WriteLock) obj;
        return isExclusive == writeLock.isExclusive;
    }

    /**
     * Enhanced hash code for write locks.
     *
     * @return hash code
     */
    @Override
    public int hashCode() {
        return java.util.Objects.hash(super.hashCode(), isExclusive);
    }
}