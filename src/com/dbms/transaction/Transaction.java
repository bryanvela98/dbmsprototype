package com.dbms.transaction;

import java.util.*;

/**
 * Represents a database transaction with ACID properties.
 * Manages transaction state, operations, and lifecycle.
 * Author: Bryan Vela
 */
public class Transaction {

    private String transactionId;
    private String userId;
    private TransactionState state;
    private Date startTime;
    private Date endTime;
    private List<TransactionOperation> operations;
    private Map<String, Object> savepoints; // For nested transactions (advanced)

    // Transaction states
    public enum TransactionState {
        ACTIVE,
        PREPARING,
        COMMITTED,
        ABORTED,
        FAILED
    }

    // Constructors

    /**
     * Constructor with user ID - generates automatic transaction ID.
     *
     * @param userId the user ID associated with this transaction
     */
    public Transaction(String userId) {
        this(generateTransactionId(), userId);
    }

    /**
     * Constructor with transaction ID and user ID.
     *
     * @param transactionId the unique transaction identifier
     * @param userId        the user ID associated with this transaction
     */
    public Transaction(String transactionId, String userId) {
        this.transactionId = transactionId;
        this.userId = userId;
        this.state = TransactionState.ACTIVE;
        this.startTime = null;
        this.endTime = null;
        this.operations = new ArrayList<>();
        this.savepoints = new HashMap<>();
    }

    // STATE MANAGEMENT

    /**
     * Gets the current transaction state.
     *
     * @return the current transaction state
     */
    public TransactionState getState() {
        return state;
    }

    /**
     * Sets the transaction state.
     *
     * @param state the new transaction state
     */
    public void setState(TransactionState state) {
        this.state = state;

        // Set end time when transaction finishes
        if (isFinished() && endTime == null) {
            this.endTime = new Date();
        }
    }

    /**
     * Checks if the transaction is active.
     *
     * @return true if transaction is active, false otherwise
     */
    public boolean isActive() {
        return state == TransactionState.ACTIVE || state == TransactionState.PREPARING;
    }

    /**
     * Checks if the transaction is finished.
     *
     * @return true if transaction is finished, false otherwise
     */
    public boolean isFinished() {
        return state == TransactionState.COMMITTED ||
                state == TransactionState.ABORTED ||
                state == TransactionState.FAILED;
    }

    /**
     * Gets the transaction duration in milliseconds.
     *
     * @return duration in milliseconds, or -1 if transaction hasn't started
     */
    public long getDurationMs() {
        if (startTime == null) {
            return -1;
        }

        Date endTimeToUse = endTime != null ? endTime : new Date();
        return endTimeToUse.getTime() - startTime.getTime();
    }

    // OPERATION MANAGEMENT

    /**
     * Adds an operation to this transaction.
     *
     * @param operation the operation to add
     */
    public void addOperation(TransactionOperation operation) {
        if (operation != null) {
            operations.add(operation);
        }
    }

    /**
     * Gets all operations in this transaction.
     *
     * @return list of transaction operations
     */
    public List<TransactionOperation> getOperations() {
        return new ArrayList<>(operations);
    }

    /**
     * Gets the number of operations in this transaction.
     *
     * @return operation count
     */
    public int getOperationCount() {
        return operations.size();
    }

    /**
     * Gets the last operation added to this transaction.
     *
     * @return the last operation, or null if no operations exist
     */
    public TransactionOperation getLastOperation() {
        if (operations.isEmpty()) {
            return null;
        }
        return operations.get(operations.size() - 1);
    }

    // Transaction control

    /**
     * Begins the transaction by setting start time and active state.
     */
    public void begin() {
        this.startTime = new Date();
        this.state = TransactionState.ACTIVE;
        this.endTime = null;
    }

    /**
     * Checks if the transaction can be committed.
     *
     * @return true if transaction can be committed, false otherwise
     */
    public boolean canCommit() {
        return state == TransactionState.ACTIVE || state == TransactionState.PREPARING;
    }

    /**
     * Checks if the transaction can be rolled back.
     *
     * @return true if transaction can be rolled back, false otherwise
     */
    public boolean canRollback() {
        return state == TransactionState.ACTIVE ||
                state == TransactionState.PREPARING ||
                state == TransactionState.FAILED;
    }

    /**
     * Marks the transaction for commit (preparing state).
     */
    public void markForCommit() {
        if (canCommit()) {
            this.state = TransactionState.PREPARING;
        }
    }

    /**
     * Marks the transaction for rollback (aborted state).
     */
    public void markForRollback() {
        if (canRollback()) {
            this.state = TransactionState.ABORTED;
            if (endTime == null) {
                this.endTime = new Date();
            }
        }
    }

    // Getters and setters

    /**
     * Gets the transaction ID.
     *
     * @return the transaction ID
     */
    public String getTransactionId() {
        return transactionId;
    }

    /**
     * Gets the user ID.
     *
     * @return the user ID
     */
    public String getUserId() {
        return userId;
    }

    /**
     * Gets the transaction start time.
     *
     * @return the start time
     */
    public Date getStartTime() {
        return startTime != null ? new Date(startTime.getTime()) : null;
    }

    /**
     * Gets the transaction end time.
     *
     * @return the end time
     */
    public Date getEndTime() {
        return endTime != null ? new Date(endTime.getTime()) : null;
    }

    /**
     * Sets the transaction ID.
     *
     * @param transactionId the transaction ID
     */
    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    /**
     * Sets the user ID.
     *
     * @param userId the user ID
     */
    public void setUserId(String userId) {
        this.userId = userId;
    }

    /**
     * Gets the savepoints map.
     *
     * @return the savepoints map
     */
    public Map<String, Object> getSavepoints() {
        return new HashMap<>(savepoints);
    }

    /**
     * Adds a savepoint.
     *
     * @param name      savepoint name
     * @param savepoint savepoint object
     */
    public void addSavepoint(String name, Object savepoint) {
        savepoints.put(name, savepoint);
    }

    /**
     * Removes a savepoint.
     *
     * @param name savepoint name
     */
    public void removeSavepoint(String name) {
        savepoints.remove(name);
    }

    // Utility methods

    /**
     * Gets a summary of the transaction.
     *
     * @return transaction summary string
     */
    public String getTransactionSummary() {
        StringBuilder summary = new StringBuilder();
        summary.append("Transaction ID: ").append(transactionId).append("\n");
        summary.append("User ID: ").append(userId).append("\n");
        summary.append("State: ").append(state).append("\n");
        summary.append("Start Time: ").append(startTime).append("\n");
        summary.append("End Time: ").append(endTime).append("\n");
        summary.append("Duration: ").append(getDurationMs()).append("ms\n");
        summary.append("Operations: ").append(getOperationCount()).append("\n");

        if (!operations.isEmpty()) {
            summary.append("Affected Tables: ").append(getAffectedTables()).append("\n");
            summary.append("Operation Counts: ").append(getOperationCounts()).append("\n");
        }

        return summary.toString();
    }

    /**
     * Gets operation counts by type.
     *
     * @return map of operation types to counts
     */
    public Map<String, Integer> getOperationCounts() {
        Map<String, Integer> counts = new HashMap<>();

        for (TransactionOperation operation : operations) {
            String operationType = operation.getOperationType().name();
            counts.put(operationType, counts.getOrDefault(operationType, 0) + 1);
        }

        return counts;
    }

    /**
     * Gets list of tables affected by this transaction.
     *
     * @return list of affected table names
     */
    public List<String> getAffectedTables() {
        Set<String> tableNames = new HashSet<>();

        for (TransactionOperation operation : operations) {
            String tableName = operation.getTableName();
            if (tableName != null && !tableName.trim().isEmpty()) {
                tableNames.add(tableName);
            }
        }

        return new ArrayList<>(tableNames);
    }

    /**
     * Commits the transaction.
     */
    public void commit() {
        if (canCommit()) {
            this.state = TransactionState.COMMITTED;
            if (endTime == null) {
                this.endTime = new Date();
            }
        }
    }

    /**
     * Rolls back the transaction.
     */
    public void rollback() {
        if (canRollback()) {
            this.state = TransactionState.ABORTED;
            if (endTime == null) {
                this.endTime = new Date();
            }
        }
    }

    /**
     * Marks the transaction as failed.
     *
     * @param reason the reason for failure
     */
    public void fail(String reason) {
        this.state = TransactionState.FAILED;
        if (endTime == null) {
            this.endTime = new Date();
        }
        // Could store the failure reason if needed
    }

    // Helper methods

    /**
     * Generates a unique transaction ID.
     *
     * @return unique transaction ID
     */
    private static String generateTransactionId() {
        return "TXN_" + System.currentTimeMillis() + "_" +
                (int) (Math.random() * 1000);
    }

    /**
     * String representation of the transaction.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "Transaction{" +
                "transactionId='" + transactionId + '\'' +
                ", userId='" + userId + '\'' +
                ", state=" + state +
                ", operationCount=" + getOperationCount() +
                ", duration=" + getDurationMs() + "ms" +
                '}';
    }

    /**
     * Checks equality with another object.
     *
     * @param obj the object to compare with
     * @return true if equal, false otherwise
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        Transaction that = (Transaction) obj;
        return Objects.equals(transactionId, that.transactionId);
    }

    /**
     * Generates hash code.
     *
     * @return hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(transactionId);
    }
}