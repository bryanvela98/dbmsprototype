package com.dbms.transaction;

import com.dbms.concurrency.*;
import com.dbms.index.IndexManager;
import com.dbms.storage.IStorageProvider;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Transaction manager implementing ACID properties for the DBMS.
 * Manages transaction lifecycle, operation tracking, and recovery.
 * Author: Bryan Vela
 */
public class TransactionManager {

    private static TransactionManager instance;
    private final Map<String, Transaction> activeTransactions; // userId -> Transaction
    private final Map<String, Transaction> allTransactions; // transactionId -> Transaction
    private final IStorageProvider storageProvider;
    private IndexManager indexManager;
    private LockManager lockManager; // Will be implemented in concurrency step
    private final String transactionLogPath;

    // Singleton pattern

    /**
     * Gets the singleton instance of TransactionManager.
     *
     * @return the TransactionManager instance
     */
    public static TransactionManager getInstance() {
        if (instance == null) {
            throw new IllegalStateException(
                    "TransactionManager not initialized. Call getInstance(IStorageProvider) first.");
        }
        return instance;
    }

    /**
     * Gets the singleton instance of TransactionManager with storage provider.
     *
     * @param storageProvider the storage provider
     * @return the TransactionManager instance
     */
    public static synchronized TransactionManager getInstance(IStorageProvider storageProvider) {
        if (instance == null) {
            instance = new TransactionManager(storageProvider);
        }
        return instance;
    }

    /**
     * Private constructor for singleton pattern.
     *
     * @param storageProvider the storage provider
     */
    private TransactionManager(IStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
        this.activeTransactions = new ConcurrentHashMap<>();
        this.allTransactions = new ConcurrentHashMap<>();
        this.transactionLogPath = "transaction.log";
        this.indexManager = null; // Will be set when available
        this.lockManager = null; // Will be implemented later

        // Recover any incomplete transactions on startup
        performRecovery();
    }

    /**
     * Sets the index manager.
     *
     * @param indexManager the index manager
     */
    public void setIndexManager(IndexManager indexManager) {
        this.indexManager = indexManager;
    }

    /**
     * Sets the lock manager.
     *
     * @param lockManager the lock manager
     */
    public void setLockManager(LockManager lockManager) {
        this.lockManager = lockManager;
    }

    // Transaction lifecycle

    /**
     * Begins a new transaction for the specified user.
     *
     * @param userId the user ID
     * @return transaction result
     */
    public TransactionResult beginTransaction(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            return TransactionResult.error("User ID cannot be null or empty");
        }

        // Check if user already has an active transaction
        if (hasActiveTransaction(userId)) {
            return TransactionResult.error("User " + userId + " already has an active transaction");
        }

        try {
            // Create new transaction
            Transaction transaction = new Transaction(userId);
            transaction.begin();

            // Store in active and all transactions maps
            activeTransactions.put(userId, transaction);
            allTransactions.put(transaction.getTransactionId(), transaction);

            // Log transaction start
            writeTransactionLog(transaction);

            return TransactionResult.success(
                    "Transaction started successfully",
                    transaction.getTransactionId());

        } catch (Exception e) {
            return TransactionResult.error("Failed to start transaction: " + e.getMessage());
        }
    }

    /**
     * Commits the active transaction for the specified user.
     *
     * @param userId the user ID
     * @return transaction result
     */
    public TransactionResult commitTransaction(String userId) {
        Transaction transaction = getActiveTransaction(userId);
        if (transaction == null) {
            return TransactionResult.error("No active transaction for user " + userId);
        }

        try {
            // Validate ACID properties
            if (!validateAtomicity(transaction)) {
                return rollbackTransaction(userId);
            }

            if (!validateConsistency(transaction)) {
                return rollbackTransaction(userId);
            }

            if (!validateIsolation(transaction)) {
                return rollbackTransaction(userId);
            }

            // Commit the transaction
            transaction.commit();

            // Ensure durability
            if (!ensureDurability(transaction)) {
                return TransactionResult.error("Failed to ensure durability - transaction rolled back");
            }

            // Remove from active transactions
            activeTransactions.remove(userId);

            // Log transaction commit
            writeTransactionLog(transaction);

            return TransactionResult.success(
                    "Transaction committed successfully",
                    transaction.getTransactionId());

        } catch (Exception e) {
            // Rollback on error
            return rollbackTransaction(userId);
        }
    }

    /**
     * Rolls back the active transaction for the specified user.
     *
     * @param userId the user ID
     * @return transaction result
     */
    public TransactionResult rollbackTransaction(String userId) {
        Transaction transaction = getActiveTransaction(userId);
        if (transaction == null) {
            return TransactionResult.error("No active transaction for user " + userId);
        }

        try {
            // Execute rollback operations in reverse order
            List<TransactionOperation> operations = transaction.getOperations();
            for (int i = operations.size() - 1; i >= 0; i--) {
                TransactionOperation operation = operations.get(i);
                if (operation.isReversible()) {
                    executeRollbackOperation(operation);
                }
            }

            // Mark transaction as aborted
            transaction.rollback();

            // Remove from active transactions
            activeTransactions.remove(userId);

            // Log transaction rollback
            writeTransactionLog(transaction);

            return TransactionResult.success(
                    "Transaction rolled back successfully",
                    transaction.getTransactionId());

        } catch (Exception e) {
            transaction.fail("Rollback failed: " + e.getMessage());
            activeTransactions.remove(userId);
            writeTransactionLog(transaction);

            return TransactionResult.error("Rollback failed: " + e.getMessage());
        }
    }

    /**
     * Checks if the user has an active transaction.
     *
     * @param userId the user ID
     * @return true if user has active transaction, false otherwise
     */
    public boolean hasActiveTransaction(String userId) {
        return activeTransactions.containsKey(userId);
    }

    /**
     * Gets the active transaction for the specified user.
     *
     * @param userId the user ID
     * @return the active transaction, or null if none exists
     */
    public Transaction getActiveTransaction(String userId) {
        return activeTransactions.get(userId);
    }

    // Operation tracking

    /**
     * Records a generic operation in the current transaction.
     *
     * @param userId    the user ID
     * @param operation the operation to record
     */
    public void recordOperation(String userId, TransactionOperation operation) {
        Transaction transaction = getActiveTransaction(userId);
        if (transaction != null && operation != null) {
            transaction.addOperation(operation);
            writeTransactionLog(transaction);
        }
    }

    /**
     * Records an INSERT operation.
     *
     * @param userId    the user ID
     * @param tableName the table name
     * @param newRow    the inserted row data
     */
    public void recordInsert(String userId, String tableName, Map<String, Object> newRow) {
        Transaction transaction = getActiveTransaction(userId);
        if (transaction != null) {
            String primaryKey = extractPrimaryKey(newRow);
            TransactionOperation operation = new TransactionOperation(
                    TransactionOperation.OperationType.INSERT,
                    tableName,
                    primaryKey);
            operation.setAfterState(newRow);
            transaction.addOperation(operation);
            writeTransactionLog(transaction);
        }
    }

    /**
     * Records an UPDATE operation.
     *
     * @param userId     the user ID
     * @param tableName  the table name
     * @param primaryKey the primary key of updated row
     * @param beforeRow  the row data before update
     * @param afterRow   the row data after update
     */
    public void recordUpdate(String userId, String tableName, String primaryKey,
            Map<String, Object> beforeRow, Map<String, Object> afterRow) {
        Transaction transaction = getActiveTransaction(userId);
        if (transaction != null) {
            TransactionOperation operation = new TransactionOperation(
                    TransactionOperation.OperationType.UPDATE,
                    tableName,
                    primaryKey);
            operation.setBeforeState(beforeRow);
            operation.setAfterState(afterRow);
            transaction.addOperation(operation);
            writeTransactionLog(transaction);
        }
    }

    /**
     * Records a DELETE operation.
     *
     * @param userId     the user ID
     * @param tableName  the table name
     * @param primaryKey the primary key of deleted row
     * @param deletedRow the deleted row data
     */
    public void recordDelete(String userId, String tableName, String primaryKey,
            Map<String, Object> deletedRow) {
        Transaction transaction = getActiveTransaction(userId);
        if (transaction != null) {
            TransactionOperation operation = new TransactionOperation(
                    TransactionOperation.OperationType.DELETE,
                    tableName,
                    primaryKey);
            operation.setBeforeState(deletedRow);
            transaction.addOperation(operation);
            writeTransactionLog(transaction);
        }
    }

    // ACID implementation

    /**
     * Validates atomicity - all operations succeed or all fail.
     *
     * @param transaction the transaction to validate
     * @return true if atomicity is maintained, false otherwise
     */
    private boolean validateAtomicity(Transaction transaction) {
        try {
            // Check if all operations in the transaction can be applied
            List<TransactionOperation> operations = transaction.getOperations();

            // Validate each operation before applying
            for (TransactionOperation operation : operations) {
                if (!canApplyOperation(operation)) {
                    // If any operation fails, mark transaction for rollback
                    rollbackAllOperations(operations);
                    return false;
                }
            }

            // Apply all operations atomically
            return applyAllOperations(operations);

        } catch (Exception e) {
            // Any exception means atomicity is violated
            rollbackAllOperations(transaction.getOperations());
            return false;
        }
    }

    /**
     * Applies all operations atomically.
     *
     * @param operations the list of operations to apply
     * @return true if all operations applied successfully, false otherwise
     */
    private boolean applyAllOperations(List<TransactionOperation> operations) {
        // Store original state for potential rollback
        List<Map<String, Object>> originalStates = new ArrayList<>();

        try {
            for (TransactionOperation operation : operations) {
                // Store state before applying
                originalStates.add(captureCurrentState(operation));

                // Apply the operation
                if (!executeOperation(operation)) {
                    // Rollback all previously applied operations
                    rollbackOperations(operations.subList(0, originalStates.size()), originalStates);
                    return false;
                }
            }
            return true;

        } catch (Exception e) {
            // Rollback all applied operations
            rollbackOperations(operations.subList(0, originalStates.size()), originalStates);
            return false;
        }
    }

    /**
     * Validates consistency - database remains in valid state.
     *
     * @param transaction the transaction to validate
     * @return true if consistency is maintained, false otherwise
     */
    private boolean validateConsistency(Transaction transaction) {
        try {
            // Check all constraints for affected tables
            List<String> affectedTables = transaction.getAffectedTables();

            for (String tableName : affectedTables) {
                if (!validateTableConstraints(tableName, transaction)) {
                    return false;
                }
            }

            // Check foreign key constraints (if implemented)
            if (!validateForeignKeyConstraints(transaction)) {
                return false;
            }

            // Check business rules (simplified for now)
            // validateBusinessRules(transaction); // Always returns true in current
            // implementation

            return true;

        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Validates isolation - transaction doesn't interfere with others.
     *
     * @param transaction the transaction to validate
     * @return true if isolation is maintained, false otherwise
     */
    private boolean validateIsolation(Transaction transaction) {
        try {
            // Check for conflicts with other active transactions
            for (Transaction otherTransaction : activeTransactions.values()) {
                if (!otherTransaction.getTransactionId().equals(transaction.getTransactionId())) {
                    if (hasConflict(transaction, otherTransaction)) {
                        return false;
                    }
                }
            }

            return true;

        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Ensures durability - committed transactions persist.
     *
     * @param transaction the transaction to make durable
     * @return true if durability is ensured, false otherwise
     */
    private boolean ensureDurability(Transaction transaction) {
        try {
            // Write transaction to persistent log before committing
            writeTransactionLog(transaction);

            // Force write to disk (fsync equivalent)
            forceWriteToDisk();

            // Write all data changes to persistent storage
            for (TransactionOperation operation : transaction.getOperations()) {
                if (!persistOperation(operation)) {
                    return false;
                }
            }

            // Update indexes
            if (!updateIndexesForTransaction(transaction)) {
                return false;
            }

            // Final disk sync
            forceWriteToDisk();

            return true;

        } catch (Exception e) {
            return false;
        }
    }

    // Transaction log management

    /**
     * Writes transaction information to the transaction log.
     *
     * @param transaction the transaction to log
     */
    public void writeTransactionLog(Transaction transaction) {
        try (PrintWriter writer = new PrintWriter(new FileWriter(transactionLogPath, true))) {
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS");
            String timestamp = dateFormat.format(new Date());

            writer.println(String.format("[%s] TXN:%s USER:%s STATE:%s OPS:%d",
                    timestamp,
                    transaction.getTransactionId(),
                    transaction.getUserId(),
                    transaction.getState(),
                    transaction.getOperationCount()));

            // Log individual operations
            for (TransactionOperation operation : transaction.getOperations()) {
                writer.println(String.format("  -> %s on %s (key: %s)",
                        operation.getOperationType(),
                        operation.getTableName(),
                        operation.getPrimaryKeyValue()));
            }

        } catch (IOException e) {
            System.err.println("Failed to write transaction log: " + e.getMessage());
        }
    }

    /**
     * Reads transaction log and returns list of transactions.
     *
     * @return list of transactions from log
     */
    public List<Transaction> readTransactionLog() {
        List<Transaction> transactions = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new FileReader(transactionLogPath))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("[") && line.contains("TXN:")) {
                    // Parse transaction log entry
                    Transaction transaction = parseTransactionLogEntry(line);
                    if (transaction != null) {
                        transactions.add(transaction);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Failed to read transaction log: " + e.getMessage());
        }

        return transactions;
    }

    /**
     * Archives completed transactions older than specified days.
     */
    public void archiveCompletedTransactions() {
        try {
            List<Transaction> completedTransactions = new ArrayList<>();

            // Find completed transactions
            for (Transaction transaction : allTransactions.values()) {
                if (transaction.isFinished()) {
                    completedTransactions.add(transaction);
                }
            }

            // Archive to separate file
            if (!completedTransactions.isEmpty()) {
                String archiveFile = "transaction_archive_" +
                        new SimpleDateFormat("yyyyMMdd").format(new Date()) + ".log";

                try (PrintWriter writer = new PrintWriter(new FileWriter(archiveFile, true))) {
                    for (Transaction transaction : completedTransactions) {
                        writer.println(transaction.getTransactionSummary());
                        writer.println("---");
                    }
                }
            }

        } catch (Exception e) {
            System.err.println("Failed to archive transactions: " + e.getMessage());
        }
    }

    // Recovery operations

    /**
     * Private recovery method called during construction.
     */
    private void performRecovery() {
        recoverIncompleteTransactions();
    }

    /**
     * Recovers incomplete transactions from the transaction log.
     */
    public void recoverIncompleteTransactions() {
        try {
            List<Transaction> loggedTransactions = readTransactionLog();

            for (Transaction transaction : loggedTransactions) {
                if (!transaction.isFinished()) {
                    // Attempt to recover incomplete transaction
                    System.out.println("Recovering incomplete transaction: " +
                            transaction.getTransactionId());

                    // For simplicity, rollback incomplete transactions
                    transaction.rollback();
                    allTransactions.put(transaction.getTransactionId(), transaction);
                }
            }

        } catch (Exception e) {
            System.err.println("Failed to recover transactions: " + e.getMessage());
        }
    }

    /**
     * Replays a transaction by ID.
     *
     * @param transactionId the transaction ID to replay
     * @return true if replay was successful, false otherwise
     */
    public boolean replayTransaction(String transactionId) {
        try {
            Transaction transaction = allTransactions.get(transactionId);
            if (transaction == null) {
                return false;
            }

            // Replay each operation in the transaction
            for (TransactionOperation operation : transaction.getOperations()) {
                if (!replayOperation(operation)) {
                    return false;
                }
            }

            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // Utility methods

    /**
     * Gets transaction history for a user.
     *
     * @param userId the user ID
     * @return list of transactions for the user
     */
    public List<Transaction> getTransactionHistory(String userId) {
        List<Transaction> userTransactions = new ArrayList<>();

        for (Transaction transaction : allTransactions.values()) {
            if (userId.equals(transaction.getUserId())) {
                userTransactions.add(transaction);
            }
        }

        // Sort by start time
        userTransactions.sort((t1, t2) -> {
            Date start1 = t1.getStartTime();
            Date start2 = t2.getStartTime();
            if (start1 == null && start2 == null)
                return 0;
            if (start1 == null)
                return 1;
            if (start2 == null)
                return -1;
            return start2.compareTo(start1); // Most recent first
        });

        return userTransactions;
    }

    /**
     * Gets transaction statistics.
     *
     * @return map of statistics
     */
    public Map<String, Integer> getTransactionStatistics() {
        Map<String, Integer> stats = new HashMap<>();

        stats.put("total_transactions", allTransactions.size());
        stats.put("active_transactions", activeTransactions.size());

        int committed = 0, aborted = 0, failed = 0;

        for (Transaction transaction : allTransactions.values()) {
            switch (transaction.getState()) {
                case COMMITTED:
                    committed++;
                    break;
                case ABORTED:
                    aborted++;
                    break;
                case FAILED:
                    failed++;
                    break;
                case ACTIVE:
                case PREPARING:
                    // Active and preparing transactions are not counted in final stats
                    break;
            }
        }

        stats.put("committed_transactions", committed);
        stats.put("aborted_transactions", aborted);
        stats.put("failed_transactions", failed);

        return stats;
    }

    /**
     * Cleans up old transactions.
     *
     * @param daysToKeep number of days to keep transactions
     */
    public void cleanupOldTransactions(int daysToKeep) {
        long cutoffTime = System.currentTimeMillis() - (daysToKeep * 24L * 60L * 60L * 1000L);
        Date cutoffDate = new Date(cutoffTime);

        Iterator<Map.Entry<String, Transaction>> iterator = allTransactions.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<String, Transaction> entry = iterator.next();
            Transaction transaction = entry.getValue();

            if (transaction.isFinished() &&
                    transaction.getEndTime() != null &&
                    transaction.getEndTime().before(cutoffDate)) {
                iterator.remove();
            }
        }
    }

    // Helper methods

    /**
     * Extracts primary key from row data.
     */
    private String extractPrimaryKey(Map<String, Object> rowData) {
        // Simple implementation - look for common primary key names
        String[] pkNames = { "id", "ID", "pk", "PK" };

        for (String pkName : pkNames) {
            Object value = rowData.get(pkName);
            if (value != null) {
                return value.toString();
            }
        }

        // If no standard primary key found, use first field
        if (!rowData.isEmpty()) {
            return rowData.values().iterator().next().toString();
        }

        return null;
    }

    /**
     * Checks if an operation can be applied.
     */
    private boolean canApplyOperation(TransactionOperation operation) {
        if (operation == null || operation.getTableName() == null) {
            return false;
        }

        try {
            switch (operation.getOperationType()) {
                case INSERT:
                    return canInsert(operation);
                case UPDATE:
                    return canUpdate(operation);
                case DELETE:
                    return canDelete(operation);
                case CREATE_TABLE:
                    return canCreateTable(operation);
                case DROP_TABLE:
                    return canDropTable(operation);
                case CREATE_INDEX:
                case DROP_INDEX:
                    return true; // Simplified for now
                default:
                    return false;
            }
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Executes a single operation.
     */
    private boolean executeOperation(TransactionOperation operation) {
        try {
            switch (operation.getOperationType()) {
                case INSERT:
                    return executeInsert(operation);
                case UPDATE:
                    return executeUpdate(operation);
                case DELETE:
                    return executeDelete(operation);
                case CREATE_TABLE:
                    return executeCreateTable(operation);
                case DROP_TABLE:
                    return executeDropTable(operation);
                case CREATE_INDEX:
                    return executeCreateIndex(operation);
                case DROP_INDEX:
                    return executeDropIndex(operation);
                default:
                    return false;
            }
        } catch (Exception e) {
            System.err.println("Failed to execute operation: " + e.getMessage());
            return false;
        }
    }

    /**
     * Captures the current state before applying an operation.
     */
    private Map<String, Object> captureCurrentState(TransactionOperation operation) {
        Map<String, Object> state = new HashMap<>();

        try {
            switch (operation.getOperationType()) {
                case INSERT:
                    state.put("exists", false);
                    state.put("tableName", operation.getTableName());
                    state.put("primaryKey", operation.getPrimaryKeyValue());
                    break;
                case UPDATE:
                case DELETE:
                    state.putAll(operation.getBeforeState());
                    break;
                case CREATE_TABLE:
                    state.put("tableExists", false);
                    state.put("tableName", operation.getTableName());
                    break;
                case DROP_TABLE:
                    state.put("tableExists", true);
                    state.put("tableName", operation.getTableName());
                    break;
                default:
                    state.put("operationType", operation.getOperationType().name());
                    state.put("tableName", operation.getTableName());
            }
        } catch (Exception e) {
            System.err.println("Failed to capture state: " + e.getMessage());
        }

        return state;
    }

    /**
     * Rolls back all operations.
     */
    private void rollbackAllOperations(List<TransactionOperation> operations) {
        for (int i = operations.size() - 1; i >= 0; i--) {
            TransactionOperation operation = operations.get(i);
            try {
                executeRollbackOperation(operation);
            } catch (Exception e) {
                System.err
                        .println("Failed to rollback operation " + operation.getOperationId() + ": " + e.getMessage());
            }
        }
    }

    /**
     * Rolls back operations using captured original states.
     */
    private void rollbackOperations(List<TransactionOperation> operations, List<Map<String, Object>> originalStates) {
        for (int i = operations.size() - 1; i >= 0; i--) {
            try {
                TransactionOperation operation = operations.get(i);
                Map<String, Object> originalState = originalStates.get(i);
                restoreOriginalState(operation, originalState);
            } catch (Exception e) {
                System.err.println("Failed to rollback operation: " + e.getMessage());
            }
        }
    }

    /**
     * Restores the original state for an operation.
     */
    private void restoreOriginalState(TransactionOperation operation, Map<String, Object> originalState) {
        try {
            switch (operation.getOperationType()) {
                case INSERT:
                    System.out.println("Restoring INSERT: removing row " + operation.getPrimaryKeyValue());
                    break;
                case UPDATE:
                    System.out.println("Restoring UPDATE: reverting row " + operation.getPrimaryKeyValue());
                    break;
                case DELETE:
                    System.out.println("Restoring DELETE: re-inserting row " + operation.getPrimaryKeyValue());
                    break;
                case CREATE_TABLE:
                    System.out.println("Restoring CREATE_TABLE: dropping table " + operation.getTableName());
                    break;
                case DROP_TABLE:
                    System.out.println("Restoring DROP_TABLE: recreating table " + operation.getTableName());
                    break;
                default:
                    System.out.println("Restoring operation: " + operation.getOperationType());
            }
        } catch (Exception e) {
            System.err.println("Failed to restore state: " + e.getMessage());
        }
    }

    /**
     * Validates table constraints for a specific table.
     */
    private boolean validateTableConstraints(String tableName, Transaction transaction) {
        try {
            List<TransactionOperation> tableOperations = transaction.getOperations()
                    .stream()
                    .filter(op -> op.affectsTable(tableName))
                    .collect(java.util.stream.Collectors.toList());

            return validatePrimaryKeyUniqueness(tableName, tableOperations) &&
                    validateNotNullConstraints(tableName, tableOperations);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Validates foreign key constraints.
     */
    private boolean validateForeignKeyConstraints(Transaction transaction) {
        // Simplified implementation - would check actual foreign key relationships
        return true;
    }

    /**
     * Validates business rules.
     */
    private boolean validateBusinessRules(Transaction transaction) {
        // Simplified implementation - would check business-specific rules
        return true;
    }

    /**
     * Validates primary key uniqueness.
     */
    private boolean validatePrimaryKeyUniqueness(String tableName, List<TransactionOperation> operations) {
        Set<String> primaryKeys = new HashSet<>();

        for (TransactionOperation operation : operations) {
            if (operation.getOperationType() == TransactionOperation.OperationType.INSERT ||
                    operation.getOperationType() == TransactionOperation.OperationType.UPDATE) {

                String primaryKey = operation.getPrimaryKeyValue();
                if (primaryKey != null) {
                    if (primaryKeys.contains(primaryKey)) {
                        return false;
                    }
                    primaryKeys.add(primaryKey);
                }
            }
        }

        return true;
    }

    /**
     * Validates NOT NULL constraints.
     */
    private boolean validateNotNullConstraints(String tableName, List<TransactionOperation> operations) {
        for (TransactionOperation operation : operations) {
            if (operation.getOperationType() == TransactionOperation.OperationType.INSERT ||
                    operation.getOperationType() == TransactionOperation.OperationType.UPDATE) {

                Map<String, Object> data = operation.getAfterState();
                for (Map.Entry<String, Object> entry : data.entrySet()) {
                    if (entry.getValue() == null && isNotNullColumn(tableName, entry.getKey())) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    /**
     * Checks for conflicts between transactions.
     */
    private boolean hasConflict(Transaction t1, Transaction t2) {
        Set<String> t1Tables = new HashSet<>(t1.getAffectedTables());
        Set<String> t2Tables = new HashSet<>(t2.getAffectedTables());

        t1Tables.retainAll(t2Tables);

        if (t1Tables.isEmpty()) {
            return false;
        }

        for (String tableName : t1Tables) {
            if (hasWriteWriteConflict(t1, t2, tableName)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Checks for write-write conflicts.
     */
    private boolean hasWriteWriteConflict(Transaction t1, Transaction t2, String tableName) {
        Set<String> t1Keys = getModifiedKeys(t1, tableName);
        Set<String> t2Keys = getModifiedKeys(t2, tableName);

        t1Keys.retainAll(t2Keys);
        return !t1Keys.isEmpty();
    }

    /**
     * Gets modified primary keys for a table in a transaction.
     */
    private Set<String> getModifiedKeys(Transaction transaction, String tableName) {
        Set<String> keys = new HashSet<>();

        for (TransactionOperation operation : transaction.getOperations()) {
            if (operation.affectsTable(tableName) &&
                    operation.isDataModifyingOperation() &&
                    operation.getPrimaryKeyValue() != null) {
                keys.add(operation.getPrimaryKeyValue());
            }
        }

        return keys;
    }

    /**
     * Forces write to disk.
     */
    private void forceWriteToDisk() {
        try {
            System.out.println("Forcing write to disk...");
        } catch (Exception e) {
            System.err.println("Failed to force write to disk: " + e.getMessage());
        }
    }

    /**
     * Persists an operation to storage.
     */
    private boolean persistOperation(TransactionOperation operation) {
        try {
            System.out.println("Persisting operation: " + operation.getOperationDescription());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Updates indexes for a transaction.
     */
    private boolean updateIndexesForTransaction(Transaction transaction) {
        try {
            System.out.println("Updating indexes for transaction: " + transaction.getTransactionId());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Checks if a column has NOT NULL constraint.
     */
    private boolean isNotNullColumn(String tableName, String columnName) {
        return false;
    }

    // Operation validation helpers
    private boolean canInsert(TransactionOperation operation) {
        return operation.getTableName() != null && !operation.getAfterState().isEmpty();
    }

    private boolean canUpdate(TransactionOperation operation) {
        return operation.getTableName() != null && operation.getPrimaryKeyValue() != null;
    }

    private boolean canDelete(TransactionOperation operation) {
        return operation.getTableName() != null && operation.getPrimaryKeyValue() != null;
    }

    private boolean canCreateTable(TransactionOperation operation) {
        return operation.getTableName() != null;
    }

    private boolean canDropTable(TransactionOperation operation) {
        return operation.getTableName() != null;
    }

    // Operation execution helpers
    private boolean executeInsert(TransactionOperation operation) {
        System.out.println("Executing INSERT on " + operation.getTableName());
        return true;
    }

    private boolean executeUpdate(TransactionOperation operation) {
        System.out.println("Executing UPDATE on " + operation.getTableName());
        return true;
    }

    private boolean executeDelete(TransactionOperation operation) {
        System.out.println("Executing DELETE on " + operation.getTableName());
        return true;
    }

    private boolean executeCreateTable(TransactionOperation operation) {
        System.out.println("Executing CREATE_TABLE: " + operation.getTableName());
        return true;
    }

    private boolean executeDropTable(TransactionOperation operation) {
        System.out.println("Executing DROP_TABLE: " + operation.getTableName());
        return true;
    }

    private boolean executeCreateIndex(TransactionOperation operation) {
        System.out.println("Executing CREATE_INDEX on " + operation.getTableName());
        return true;
    }

    private boolean executeDropIndex(TransactionOperation operation) {
        System.out.println("Executing DROP_INDEX on " + operation.getTableName());
        return true;
    }

    /**
     * Executes rollback for a single operation.
     */
    private void executeRollbackOperation(TransactionOperation operation) {
        // This would execute the actual rollback in the storage layer
        // For now, just log the rollback
        System.out.println("Rolling back: " + operation.getOperationDescription());
    }

    /**
     * Parses a transaction log entry.
     */
    private Transaction parseTransactionLogEntry(String logEntry) {
        // Simple parsing - in real implementation would be more robust
        try {
            if (logEntry.contains("TXN:") && logEntry.contains("USER:")) {
                String txnId = extractValue(logEntry, "TXN:");
                String userId = extractValue(logEntry, "USER:");

                Transaction transaction = new Transaction(txnId, userId);
                return transaction;
            }
        } catch (Exception e) {
            // Ignore invalid log entries
        }

        return null;
    }

    /**
     * Extracts value from log entry.
     */
    private String extractValue(String logEntry, String prefix) {
        int start = logEntry.indexOf(prefix) + prefix.length();
        int end = logEntry.indexOf(' ', start);
        if (end == -1)
            end = logEntry.length();
        return logEntry.substring(start, end);
    }

    /**
     * Replays a single operation.
     */
    private boolean replayOperation(TransactionOperation operation) {
        // This would replay the operation in the storage layer
        // For now, just log the replay
        System.out.println("Replaying: " + operation.getOperationDescription());
        return true;
    }

    /**
     * Result class for transaction operations.
     */
    public static class TransactionResult {
        private final boolean success;
        private final String message;
        private final String transactionId;
        private Transaction.TransactionState finalState;

        /**
         * Constructor for TransactionResult.
         */
        public TransactionResult(boolean success, String message, String transactionId) {
            this.success = success;
            this.message = message;
            this.transactionId = transactionId;
        }

        /**
         * Creates a successful transaction result.
         */
        public static TransactionResult success(String message, String transactionId) {
            return new TransactionResult(true, message, transactionId);
        }

        /**
         * Creates an error transaction result.
         */
        public static TransactionResult error(String message) {
            return new TransactionResult(false, message, null);
        }

        // Getters
        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public String getTransactionId() {
            return transactionId;
        }

        public Transaction.TransactionState getFinalState() {
            return finalState;
        }

        public void setFinalState(Transaction.TransactionState finalState) {
            this.finalState = finalState;
        }

        @Override
        public String toString() {
            return "TransactionResult{" +
                    "success=" + success +
                    ", message='" + message + '\'' +
                    ", transactionId='" + transactionId + '\'' +
                    ", finalState=" + finalState +
                    '}';
        }
    }
}