package com.dbms.transaction;

import java.util.*;

/**
 * Represents a single operation within a database transaction.
 * Tracks operation details and supports rollback functionality.
 * Author: Bryan Vela
 */
public class TransactionOperation {

    private String operationId;
    private OperationType operationType;
    private String tableName;
    private Map<String, Object> beforeState; // Data before operation
    private Map<String, Object> afterState; // Data after operation
    private String primaryKeyValue;
    private Date operationTime;
    private boolean isReversible;

    // Operation types
    public enum OperationType {
        INSERT,
        UPDATE,
        DELETE,
        CREATE_TABLE,
        DROP_TABLE,
        CREATE_INDEX,
        DROP_INDEX
    }

    // Constructors

    /**
     * Constructor with operation type and table name.
     *
     * @param type      the type of operation
     * @param tableName the table affected by the operation
     */
    public TransactionOperation(OperationType type, String tableName) {
        this(type, tableName, null);
    }

    /**
     * Constructor with operation type, table name, and primary key.
     *
     * @param type            the type of operation
     * @param tableName       the table affected by the operation
     * @param primaryKeyValue the primary key value of affected row
     */
    public TransactionOperation(OperationType type, String tableName, String primaryKeyValue) {
        this.operationId = generateOperationId();
        this.operationType = type;
        this.tableName = tableName;
        this.primaryKeyValue = primaryKeyValue;
        this.operationTime = new Date();
        this.beforeState = new HashMap<>();
        this.afterState = new HashMap<>();
        this.isReversible = determineReversibility(type);
    }

    // State management

    /**
     * Sets the before state of the data.
     *
     * @param beforeState map containing data before the operation
     */
    public void setBeforeState(Map<String, Object> beforeState) {
        this.beforeState = beforeState != null ? new HashMap<>(beforeState) : new HashMap<>();
    }

    /**
     * Sets the after state of the data.
     *
     * @param afterState map containing data after the operation
     */
    public void setAfterState(Map<String, Object> afterState) {
        this.afterState = afterState != null ? new HashMap<>(afterState) : new HashMap<>();
    }

    /**
     * Gets the before state of the data.
     *
     * @return map containing data before the operation
     */
    public Map<String, Object> getBeforeState() {
        return new HashMap<>(beforeState);
    }

    /**
     * Gets the after state of the data.
     *
     * @return map containing data after the operation
     */
    public Map<String, Object> getAfterState() {
        return new HashMap<>(afterState);
    }

    // Rollback support

    /**
     * Checks if this operation can be reversed.
     *
     * @return true if operation is reversible, false otherwise
     */
    public boolean isReversible() {
        return isReversible;
    }

    /**
     * Creates the reverse operation for rollback purposes.
     *
     * @return the reverse operation, or null if not reversible
     */
    public TransactionOperation createReverseOperation() {
        if (!isReversible) {
            return null;
        }

        TransactionOperation reverseOp;

        switch (operationType) {
            case INSERT:
                // Reverse of INSERT is DELETE
                reverseOp = new TransactionOperation(OperationType.DELETE, tableName, primaryKeyValue);
                reverseOp.setBeforeState(afterState); // What was inserted becomes what to delete
                break;

            case UPDATE:
                // Reverse of UPDATE is another UPDATE with original values
                reverseOp = new TransactionOperation(OperationType.UPDATE, tableName, primaryKeyValue);
                reverseOp.setBeforeState(afterState); // Current state becomes before state
                reverseOp.setAfterState(beforeState); // Original state becomes after state
                break;

            case DELETE:
                // Reverse of DELETE is INSERT
                reverseOp = new TransactionOperation(OperationType.INSERT, tableName, primaryKeyValue);
                reverseOp.setAfterState(beforeState); // What was deleted becomes what to insert
                break;

            case DROP_TABLE:
                // Reverse of DROP_TABLE is CREATE_TABLE (though data would be lost)
                reverseOp = new TransactionOperation(OperationType.CREATE_TABLE, tableName);
                reverseOp.setAfterState(beforeState); // Table structure info
                break;

            case CREATE_TABLE:
                // Reverse of CREATE_TABLE is DROP_TABLE
                reverseOp = new TransactionOperation(OperationType.DROP_TABLE, tableName);
                break;

            case DROP_INDEX:
                // Reverse of DROP_INDEX is CREATE_INDEX
                reverseOp = new TransactionOperation(OperationType.CREATE_INDEX, tableName);
                reverseOp.setAfterState(beforeState); // Index definition info
                break;

            case CREATE_INDEX:
                // Reverse of CREATE_INDEX is DROP_INDEX
                reverseOp = new TransactionOperation(OperationType.DROP_INDEX, tableName);
                break;

            default:
                return null;
        }

        return reverseOp;
    }

    /**
     * Gets the SQL query needed to rollback this operation.
     *
     * @return rollback SQL query string
     */
    public String getRollbackQuery() {
        if (!isReversible) {
            return null;
        }

        StringBuilder query = new StringBuilder();

        switch (operationType) {
            case INSERT:
                query.append("DELETE FROM ").append(tableName);
                if (primaryKeyValue != null) {
                    query.append(" WHERE id = '").append(primaryKeyValue).append("'");
                }
                break;

            case UPDATE:
                query.append("UPDATE ").append(tableName).append(" SET ");
                boolean first = true;
                for (Map.Entry<String, Object> entry : beforeState.entrySet()) {
                    if (!first)
                        query.append(", ");
                    query.append(entry.getKey()).append(" = ");
                    if (entry.getValue() instanceof String) {
                        query.append("'").append(entry.getValue()).append("'");
                    } else {
                        query.append(entry.getValue());
                    }
                    first = false;
                }
                if (primaryKeyValue != null) {
                    query.append(" WHERE id = '").append(primaryKeyValue).append("'");
                }
                break;

            case DELETE:
                query.append("INSERT INTO ").append(tableName).append(" (");
                String columns = String.join(", ", beforeState.keySet());
                query.append(columns).append(") VALUES (");

                List<String> values = new ArrayList<>();
                for (Object value : beforeState.values()) {
                    if (value instanceof String) {
                        values.add("'" + value + "'");
                    } else {
                        values.add(value.toString());
                    }
                }
                query.append(String.join(", ", values)).append(")");
                break;

            case CREATE_TABLE:
                query.append("DROP TABLE ").append(tableName);
                break;

            case DROP_TABLE:
                // This would require recreating the table structure
                query.append("-- Cannot fully rollback DROP TABLE without schema backup");
                break;

            case CREATE_INDEX:
                query.append("DROP INDEX ").append(tableName);
                break;

            case DROP_INDEX:
                query.append("-- Cannot rollback DROP INDEX without index definition");
                break;

            default:
                return null;
        }

        return query.toString();
    }

    // Getters

    /**
     * Gets the operation ID.
     *
     * @return the operation ID
     */
    public String getOperationId() {
        return operationId;
    }

    /**
     * Gets the operation type.
     *
     * @return the operation type
     */
    public OperationType getOperationType() {
        return operationType;
    }

    /**
     * Gets the table name.
     *
     * @return the table name
     */
    public String getTableName() {
        return tableName;
    }

    /**
     * Gets the primary key value.
     *
     * @return the primary key value
     */
    public String getPrimaryKeyValue() {
        return primaryKeyValue;
    }

    /**
     * Gets the operation time.
     *
     * @return the operation time
     */
    public Date getOperationTime() {
        return operationTime != null ? new Date(operationTime.getTime()) : null;
    }

    /**
     * Sets the reversibility of the operation.
     *
     * @param reversible whether the operation is reversible
     */
    public void setReversible(boolean reversible) {
        this.isReversible = reversible;
    }

    /**
     * Sets the primary key value.
     *
     * @param primaryKeyValue the primary key value
     */
    public void setPrimaryKeyValue(String primaryKeyValue) {
        this.primaryKeyValue = primaryKeyValue;
    }

    // Utility methods

    /**
     * Gets a human-readable description of the operation.
     *
     * @return operation description
     */
    public String getOperationDescription() {
        StringBuilder desc = new StringBuilder();
        desc.append(operationType.name()).append(" operation on table '").append(tableName).append("'");

        if (primaryKeyValue != null) {
            desc.append(" for row with key '").append(primaryKeyValue).append("'");
        }

        desc.append(" at ").append(operationTime);

        if (!beforeState.isEmpty() || !afterState.isEmpty()) {
            desc.append(" (");
            if (!beforeState.isEmpty()) {
                desc.append("before: ").append(beforeState.size()).append(" fields");
            }
            if (!afterState.isEmpty()) {
                if (!beforeState.isEmpty())
                    desc.append(", ");
                desc.append("after: ").append(afterState.size()).append(" fields");
            }
            desc.append(")");
        }

        return desc.toString();
    }

    /**
     * Checks if this operation affects the specified table.
     *
     * @param tableName the table name to check
     * @return true if operation affects the table, false otherwise
     */
    public boolean affectsTable(String tableName) {
        return this.tableName != null && this.tableName.equalsIgnoreCase(tableName);
    }

    /**
     * Checks if this operation affects the specified row.
     *
     * @param primaryKey the primary key to check
     * @return true if operation affects the row, false otherwise
     */
    public boolean affectsRow(String primaryKey) {
        return this.primaryKeyValue != null && this.primaryKeyValue.equals(primaryKey);
    }

    /**
     * Checks if this operation modifies data (INSERT, UPDATE, DELETE).
     *
     * @return true if operation modifies data, false otherwise
     */
    public boolean isDataModifyingOperation() {
        return operationType == OperationType.INSERT ||
                operationType == OperationType.UPDATE ||
                operationType == OperationType.DELETE;
    }

    /**
     * Checks if this operation modifies schema (CREATE/DROP TABLE/INDEX).
     *
     * @return true if operation modifies schema, false otherwise
     */
    public boolean isSchemaModifyingOperation() {
        return operationType == OperationType.CREATE_TABLE ||
                operationType == OperationType.DROP_TABLE ||
                operationType == OperationType.CREATE_INDEX ||
                operationType == OperationType.DROP_INDEX;
    }

    /**
     * Gets the size of state changes (number of fields affected).
     *
     * @return number of fields in before and after states combined
     */
    public int getStateChangeSize() {
        Set<String> allFields = new HashSet<>();
        allFields.addAll(beforeState.keySet());
        allFields.addAll(afterState.keySet());
        return allFields.size();
    }

    // Helper methods

    /**
     * Generates a unique operation ID.
     *
     * @return unique operation ID
     */
    private static String generateOperationId() {
        return "OP_" + System.currentTimeMillis() + "_" + (int) (Math.random() * 1000);
    }

    /**
     * Determines if an operation type is reversible.
     *
     * @param type the operation type
     * @return true if reversible, false otherwise
     */
    private boolean determineReversibility(OperationType type) {
        switch (type) {
            case INSERT:
            case UPDATE:
            case DELETE:
            case CREATE_TABLE:
            case CREATE_INDEX:
                return true;
            case DROP_TABLE:
            case DROP_INDEX:
                // These are potentially reversible but with data loss
                return false;
            default:
                return false;
        }
    }

    /**
     * String representation of the operation.
     *
     * @return string representation
     */
    @Override
    public String toString() {
        return "TransactionOperation{" +
                "operationId='" + operationId + '\'' +
                ", operationType=" + operationType +
                ", tableName='" + tableName + '\'' +
                ", primaryKeyValue='" + primaryKeyValue + '\'' +
                ", operationTime=" + operationTime +
                ", isReversible=" + isReversible +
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

        TransactionOperation that = (TransactionOperation) obj;
        return Objects.equals(operationId, that.operationId);
    }

    /**
     * Generates hash code.
     *
     * @return hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(operationId);
    }
}