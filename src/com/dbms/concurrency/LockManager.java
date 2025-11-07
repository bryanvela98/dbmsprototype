package com.dbms.concurrency;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Central lock manager for the DBMS concurrency control system.
 * Manages lock acquisition, release, deadlock detection, and conflict
 * resolution.
 * Author: Bryan Vela
 */
public class LockManager {

    private static LockManager instance;

    // Lock storage
    private final Map<String, List<Lock>> resourceLocks; // resourceId -> List of locks
    private final Map<String, Set<String>> transactionLocks; // transactionId -> Set of resourceIds
    private final Map<String, LockRequest> waitingRequests; // transactionId -> waiting lock request

    // Deadlock detection
    private final Map<String, Set<String>> waitForGraph; // transactionId -> Set of transactions it waits for
    private long deadlockCheckInterval = 5000; // 5 seconds
    private Timer deadlockDetectionTimer;

    // Configuration
    private long lockTimeoutMs = 30000; // 30 seconds default timeout
    private int maxLocksPerTransaction = 1000;

    // Thread safety
    private final ReentrantLock managerLock = new ReentrantLock();

    // Statistics
    private int deadlocksDetected = 0;
    private long totalLocksAcquired = 0;

    /**
     * Enumeration of lock operation results.
     */
    public enum LockResult {
        ACQUIRED,
        WAITING,
        DEADLOCK_DETECTED,
        TIMEOUT,
        CONFLICT,
        ERROR
    }


    /**
     * Gets the singleton instance of LockManager.
     *
     * @return the LockManager instance
     */
    public static synchronized LockManager getInstance() {
        if (instance == null) {
            instance = new LockManager();
        }
        return instance;
    }

    /**
     * Private constructor for singleton pattern.
     */
    private LockManager() {
        this.resourceLocks = new ConcurrentHashMap<>();
        this.transactionLocks = new ConcurrentHashMap<>();
        this.waitingRequests = new ConcurrentHashMap<>();
        this.waitForGraph = new ConcurrentHashMap<>();

        // Start deadlock detection after initialization
        // Note: startDeadlockDetection() will be called when first lock is acquired
    }

    /**
     * Initialize deadlock detection if not already started.
     */
    private void ensureDeadlockDetectionStarted() {
        if (deadlockDetectionTimer == null) {
            startDeadlockDetection();
        }
    }

    // Core locking operations

    /**
     * Acquires a read lock on the specified resource for the given transaction.
     *
     * @param resourceId    the resource to lock
     * @param transactionId the transaction requesting the lock
     * @return the result of the lock acquisition attempt
     */
    public LockResult acquireReadLock(String resourceId, String transactionId) {
        return acquireLock(resourceId, transactionId, Lock.LockType.READ_LOCK);
    }

    /**
     * Acquires a write lock on the specified resource for the given transaction.
     *
     * @param resourceId    the resource to lock
     * @param transactionId the transaction requesting the lock
     * @return the result of the lock acquisition attempt
     */
    public LockResult acquireWriteLock(String resourceId, String transactionId) {
        return acquireLock(resourceId, transactionId, Lock.LockType.WRITE_LOCK);
    }

    /**
     * Generic method to acquire any type of lock.
     */
    private LockResult acquireLock(String resourceId, String transactionId, Lock.LockType lockType) {
        if (resourceId == null || transactionId == null || lockType == null) {
            return LockResult.ERROR;
        }

        managerLock.lock();
        try {
            // Check if transaction already has too many locks
            Set<String> txnResources = transactionLocks.getOrDefault(transactionId, new HashSet<>());
            if (txnResources.size() >= maxLocksPerTransaction) {
                return LockResult.ERROR;
            }

            // Check if transaction already has a lock on this resource
            Lock existingLock = findTransactionLock(resourceId, transactionId);
            if (existingLock != null) {
                // Already has this lock type
                if (existingLock.getLockType() == lockType) {
                    return LockResult.ACQUIRED;
                }
                // Try to upgrade existing lock
                return upgradeLock(resourceId, transactionId, lockType);
            }

            // Get existing locks on this resource
            List<Lock> existingLocks = resourceLocks.getOrDefault(resourceId, new ArrayList<>());

            // Create new lock
            Lock newLock = createLock(resourceId, transactionId, lockType);

            // Check compatibility with existing locks
            for (Lock existingLock2 : existingLocks) {
                if (!newLock.canCoexistWith(existingLock2)) {
                    // Cannot acquire lock - add to waiting list
                    return handleWaitingLock(resourceId, transactionId, lockType, existingLocks);
                }
            }

            // Lock can be acquired
            addLock(resourceId, transactionId, newLock);
            totalLocksAcquired++;

            return LockResult.ACQUIRED;

        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Upgrades an existing lock to a new type.
     *
     * @param resourceId    the resource being locked
     * @param transactionId the transaction ID
     * @param newType       the new lock type
     * @return the result of the upgrade attempt
     */
    public LockResult upgradeLock(String resourceId, String transactionId, Lock.LockType newType) {
        managerLock.lock();
        try {
            Lock existingLock = findTransactionLock(resourceId, transactionId);
            if (existingLock == null) {
                return LockResult.ERROR;
            }

            if (!existingLock.canUpgrade(newType)) {
                return LockResult.CONFLICT;
            }

            // Remove old lock and add upgraded lock
            removeLockFromResource(resourceId, existingLock);
            Lock upgradedLock = existingLock.upgrade(newType);
            addLock(resourceId, transactionId, upgradedLock);

            return LockResult.ACQUIRED;

        } catch (Exception e) {
            return LockResult.ERROR;
        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Releases a specific lock held by a transaction.
     *
     * @param resourceId    the resource to unlock
     * @param transactionId the transaction releasing the lock
     * @return true if lock was released, false otherwise
     */
    public boolean releaseLock(String resourceId, String transactionId) {
        managerLock.lock();
        try {
            Lock lock = findTransactionLock(resourceId, transactionId);
            if (lock == null) {
                return false;
            }

            removeLock(resourceId, transactionId, lock);

            // Process any waiting requests that might now be satisfied
            processWaitingRequests();

            return true;

        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Releases all locks held by a transaction.
     *
     * @param transactionId the transaction to release all locks for
     */
    public void releaseAllLocks(String transactionId) {
        managerLock.lock();
        try {
            Set<String> resources = transactionLocks.get(transactionId);
            if (resources == null) {
                return;
            }

            // Create a copy to avoid concurrent modification
            Set<String> resourcesCopy = new HashSet<>(resources);

            for (String resourceId : resourcesCopy) {
                releaseLock(resourceId, transactionId);
            }

            // Clean up transaction locks map
            transactionLocks.remove(transactionId);

            // Remove from waiting requests
            waitingRequests.remove(transactionId);

            // Clean up wait-for graph
            waitForGraph.remove(transactionId);
            for (Set<String> waitingFor : waitForGraph.values()) {
                waitingFor.remove(transactionId);
            }

        } finally {
            managerLock.unlock();
        }
    }

    // Lock checking methods

    /**
     * Checks if a transaction has a lock on a resource.
     *
     * @param resourceId    the resource ID
     * @param transactionId the transaction ID
     * @return true if transaction has a lock on the resource
     */
    public boolean hasLock(String resourceId, String transactionId) {
        managerLock.lock();
        try {
            return findTransactionLock(resourceId, transactionId) != null;
        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Gets the type of lock a transaction has on a resource.
     *
     * @param resourceId    the resource ID
     * @param transactionId the transaction ID
     * @return the lock type, or null if no lock exists
     */
    public Lock.LockType getLockType(String resourceId, String transactionId) {
        managerLock.lock();
        try {
            Lock lock = findTransactionLock(resourceId, transactionId);
            return lock != null ? lock.getLockType() : null;
        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Gets all locks currently held on a resource.
     *
     * @param resourceId the resource ID
     * @return list of locks on the resource
     */
    public List<Lock> getResourceLocks(String resourceId) {
        managerLock.lock();
        try {
            List<Lock> locks = resourceLocks.get(resourceId);
            return locks != null ? new ArrayList<>(locks) : new ArrayList<>();
        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Gets all resources locked by a transaction.
     *
     * @param transactionId the transaction ID
     * @return set of resource IDs locked by the transaction
     */
    public Set<String> getTransactionResources(String transactionId) {
        managerLock.lock();
        try {
            Set<String> resources = transactionLocks.get(transactionId);
            return resources != null ? new HashSet<>(resources) : new HashSet<>();
        } finally {
            managerLock.unlock();
        }
    }

    // Deadlock detection and prevention

    /**
     * Starts the deadlock detection timer.
     */
    public void startDeadlockDetection() {
        if (deadlockDetectionTimer != null) {
            deadlockDetectionTimer.cancel();
        }

        deadlockDetectionTimer = new Timer("DeadlockDetection", true);
        deadlockDetectionTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                List<String> deadlockedTransactions = detectDeadlock();
                if (!deadlockedTransactions.isEmpty()) {
                    resolveDeadlock(deadlockedTransactions);
                }
            }
        }, deadlockCheckInterval, deadlockCheckInterval);
    }

    /**
     * Stops the deadlock detection timer.
     */
    public void stopDeadlockDetection() {
        if (deadlockDetectionTimer != null) {
            deadlockDetectionTimer.cancel();
            deadlockDetectionTimer = null;
        }
    }

    /**
     * Detects deadlocks using cycle detection in the wait-for graph.
     *
     * @return list of transaction IDs involved in deadlock, empty if none
     */
    public List<String> detectDeadlock() {
        managerLock.lock();
        try {
            // Use DFS to detect cycles in wait-for graph
            Set<String> visited = new HashSet<>();
            Set<String> recursionStack = new HashSet<>();

            for (String transactionId : waitForGraph.keySet()) {
                if (!visited.contains(transactionId)) {
                    List<String> cycle = detectCycleDFS(transactionId, visited, recursionStack, new ArrayList<>());
                    if (!cycle.isEmpty()) {
                        deadlocksDetected++;
                        return cycle;
                    }
                }
            }

            return new ArrayList<>();

        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Resolves a deadlock by aborting the youngest transaction.
     *
     * @param deadlockedTransactions the transactions involved in the deadlock
     * @return true if deadlock was resolved, false otherwise
     */
    public boolean resolveDeadlock(List<String> deadlockedTransactions) {
        if (deadlockedTransactions.isEmpty()) {
            return false;
        }

        managerLock.lock();
        try {
            // Simple strategy: abort the last transaction in the list (youngest)
            String victimTransaction = deadlockedTransactions.get(deadlockedTransactions.size() - 1);

            System.out.println("Deadlock detected! Aborting transaction: " + victimTransaction);

            // Release all locks held by the victim transaction
            releaseAllLocks(victimTransaction);

            return true;

        } finally {
            managerLock.unlock();
        }
    }

    // Waiting and timeout management

    /**
     * Handles a lock request that must wait.
     *
     * @param request the lock request
     * @return the result of waiting for the lock
     */
    public LockResult waitForLock(LockRequest request) {
        managerLock.lock();
        try {
            // Add to waiting requests
            waitingRequests.put(request.getTransactionId(), request);

            // Update wait-for graph
            updateWaitForGraph(request);

            // Check for immediate deadlock
            List<String> deadlock = detectDeadlock();
            if (!deadlock.isEmpty() && deadlock.contains(request.getTransactionId())) {
                waitingRequests.remove(request.getTransactionId());
                return LockResult.DEADLOCK_DETECTED;
            }

            return LockResult.WAITING;

        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Processes waiting lock requests to see if any can now be satisfied.
     */
    public void processWaitingRequests() {
        List<LockRequest> satisfiedRequests = new ArrayList<>();

        for (LockRequest request : waitingRequests.values()) {
            if (canSatisfyRequest(request)) {
                satisfiedRequests.add(request);
            } else if (request.isExpired()) {
                handleLockTimeout(request.getTransactionId());
            }
        }

        // Process satisfied requests
        for (LockRequest request : satisfiedRequests) {
            waitingRequests.remove(request.getTransactionId());
            acquireLock(request.getResourceId(), request.getTransactionId(), request.getRequestedType());
        }
    }

    /**
     * Handles a lock timeout for a transaction.
     *
     * @param transactionId the transaction that timed out
     */
    public void handleLockTimeout(String transactionId) {
        managerLock.lock();
        try {
            waitingRequests.remove(transactionId);
            // Could also abort the transaction here
            System.out.println("Lock timeout for transaction: " + transactionId);
        } finally {
            managerLock.unlock();
        }
    }

    // Statistics and monitoring

    /**
     * Gets comprehensive lock statistics.
     *
     * @return lock statistics object
     */
    public LockStatistics getLockStatistics() {
        managerLock.lock();
        try {
            int totalLocks = 0;
            int readLocks = 0;
            int writeLocks = 0;
            long totalHoldTime = 0;
            int lockCount = 0;

            for (List<Lock> locks : resourceLocks.values()) {
                for (Lock lock : locks) {
                    totalLocks++;
                    lockCount++;
                    totalHoldTime += lock.getHoldTimeMs();

                    if (lock.getLockType() == Lock.LockType.READ_LOCK) {
                        readLocks++;
                    } else if (lock.getLockType() == Lock.LockType.WRITE_LOCK) {
                        writeLocks++;
                    }
                }
            }

            long averageHoldTime = lockCount > 0 ? totalHoldTime / lockCount : 0;

            return new LockStatistics(
                    totalLocks,
                    readLocks,
                    writeLocks,
                    waitingRequests.size(),
                    deadlocksDetected,
                    averageHoldTime);

        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Gets lock counts by type.
     *
     * @return map of lock type to count
     */
    public Map<String, Integer> getLockCounts() {
        managerLock.lock();
        try {
            Map<String, Integer> counts = new HashMap<>();
            counts.put("READ_LOCKS", 0);
            counts.put("WRITE_LOCKS", 0);
            counts.put("INTENTION_READ", 0);
            counts.put("INTENTION_WRITE", 0);
            counts.put("WAITING_REQUESTS", waitingRequests.size());

            for (List<Lock> locks : resourceLocks.values()) {
                for (Lock lock : locks) {
                    String type = lock.getLockType().name();
                    counts.put(type, counts.getOrDefault(type, 0) + 1);
                }
            }

            return counts;

        } finally {
            managerLock.unlock();
        }
    }

    /**
     * Gets active lock conflicts.
     *
     * @return list of active conflicts
     */
    public List<LockConflict> getActiveConflicts() {
        managerLock.lock();
        try {
            List<LockConflict> conflicts = new ArrayList<>();

            for (Map.Entry<String, List<Lock>> entry : resourceLocks.entrySet()) {
                String resourceId = entry.getKey();
                List<Lock> locks = entry.getValue();

                if (locks.size() > 1) {
                    // Check for conflicts
                    for (int i = 0; i < locks.size(); i++) {
                        for (int j = i + 1; j < locks.size(); j++) {
                            Lock lock1 = locks.get(i);
                            Lock lock2 = locks.get(j);

                            if (!lock1.isCompatible(lock2)) {
                                List<String> conflictingTxns = Arrays.asList(
                                        lock1.getTransactionId(),
                                        lock2.getTransactionId());
                                conflicts.add(new LockConflict(resourceId, conflictingTxns, new Date()));
                            }
                        }
                    }
                }
            }

            return conflicts;

        } finally {
            managerLock.unlock();
        }
    }

    // Helper methods

    private Lock createLock(String resourceId, String transactionId, Lock.LockType lockType) {
        switch (lockType) {
            case READ_LOCK:
                return new ReadLock(resourceId, transactionId);
            case WRITE_LOCK:
                return new WriteLock(resourceId, transactionId);
            case INTENTION_READ:
                return new IntentionReadLock(resourceId, transactionId);
            case INTENTION_WRITE:
                return new IntentionWriteLock(resourceId, transactionId);
            default:
                throw new IllegalArgumentException("Unsupported lock type: " + lockType);
        }
    }

    private Lock findTransactionLock(String resourceId, String transactionId) {
        List<Lock> locks = resourceLocks.get(resourceId);
        if (locks == null) {
            return null;
        }

        for (Lock lock : locks) {
            if (lock.isOwnedBy(transactionId)) {
                return lock;
            }
        }

        return null;
    }

    private void addLock(String resourceId, String transactionId, Lock lock) {
        // Add to resource locks
        resourceLocks.computeIfAbsent(resourceId, k -> new ArrayList<>()).add(lock);

        // Add to transaction locks
        transactionLocks.computeIfAbsent(transactionId, k -> new HashSet<>()).add(resourceId);
    }

    private void removeLock(String resourceId, String transactionId, Lock lock) {
        removeLockFromResource(resourceId, lock);

        // Remove from transaction locks
        Set<String> txnResources = transactionLocks.get(transactionId);
        if (txnResources != null) {
            txnResources.remove(resourceId);
            if (txnResources.isEmpty()) {
                transactionLocks.remove(transactionId);
            }
        }
    }

    private void removeLockFromResource(String resourceId, Lock lock) {
        List<Lock> locks = resourceLocks.get(resourceId);
        if (locks != null) {
            locks.remove(lock);
            if (locks.isEmpty()) {
                resourceLocks.remove(resourceId);
            }
        }
    }

    private LockResult handleWaitingLock(String resourceId, String transactionId, Lock.LockType lockType,
            List<Lock> conflictingLocks) {
        // conflictingLocks parameter kept for future enhancement (conflict priority
        // analysis)
        LockRequest request = new LockRequest(resourceId, transactionId, lockType, lockTimeoutMs);
        return waitForLock(request);
    }

    private void updateWaitForGraph(LockRequest request) {
        String waitingTransaction = request.getTransactionId();
        String resourceId = request.getResourceId();

        List<Lock> conflictingLocks = resourceLocks.get(resourceId);
        if (conflictingLocks != null) {
            Set<String> waitingFor = new HashSet<>();

            for (Lock lock : conflictingLocks) {
                if (!lock.isOwnedBy(waitingTransaction)) {
                    waitingFor.add(lock.getTransactionId());
                }
            }

            if (!waitingFor.isEmpty()) {
                waitForGraph.put(waitingTransaction, waitingFor);
            }
        }
    }

    private List<String> detectCycleDFS(String node, Set<String> visited, Set<String> recursionStack,
            List<String> path) {
        visited.add(node);
        recursionStack.add(node);
        path.add(node);

        Set<String> neighbors = waitForGraph.get(node);
        if (neighbors != null) {
            for (String neighbor : neighbors) {
                if (!visited.contains(neighbor)) {
                    List<String> cycle = detectCycleDFS(neighbor, visited, recursionStack, new ArrayList<>(path));
                    if (!cycle.isEmpty()) {
                        return cycle;
                    }
                } else if (recursionStack.contains(neighbor)) {
                    // Found a cycle
                    List<String> cycle = new ArrayList<>(path);
                    cycle.add(neighbor);
                    return cycle;
                }
            }
        }

        recursionStack.remove(node);
        return new ArrayList<>();
    }

    private boolean canSatisfyRequest(LockRequest request) {
        String resourceId = request.getResourceId();
        String transactionId = request.getTransactionId();
        Lock.LockType requestedType = request.getRequestedType();

        List<Lock> existingLocks = resourceLocks.get(resourceId);
        if (existingLocks == null || existingLocks.isEmpty()) {
            return true;
        }

        Lock newLock = createLock(resourceId, transactionId, requestedType);

        for (Lock existingLock : existingLocks) {
            if (!newLock.canCoexistWith(existingLock)) {
                return false;
            }
        }

        return true;
    }

    // Inner classes

    /**
     * Represents a lock request that may be waiting.
     */
    public static class LockRequest {
        private final String resourceId;
        private final String transactionId;
        private final Lock.LockType requestedType;
        private final Date requestTime;
        private final long timeoutMs;

        public LockRequest(String resourceId, String transactionId, Lock.LockType requestedType, long timeoutMs) {
            this.resourceId = resourceId;
            this.transactionId = transactionId;
            this.requestedType = requestedType;
            this.requestTime = new Date();
            this.timeoutMs = timeoutMs;
        }

        public String getResourceId() {
            return resourceId;
        }

        public String getTransactionId() {
            return transactionId;
        }

        public Lock.LockType getRequestedType() {
            return requestedType;
        }

        public Date getRequestTime() {
            return new Date(requestTime.getTime());
        }

        public long getTimeoutMs() {
            return timeoutMs;
        }

        public boolean isExpired() {
            return System.currentTimeMillis() - requestTime.getTime() > timeoutMs;
        }

        public long getWaitTimeMs() {
            return System.currentTimeMillis() - requestTime.getTime();
        }
    }

    /**
     * Represents a conflict between locks.
     */
    public static class LockConflict {
        private final String resourceId;
        private final List<String> conflictingTransactions;
        private final Date conflictTime;

        public LockConflict(String resourceId, List<String> conflictingTransactions, Date conflictTime) {
            this.resourceId = resourceId;
            this.conflictingTransactions = new ArrayList<>(conflictingTransactions);
            this.conflictTime = new Date(conflictTime.getTime());
        }

        public String getResourceId() {
            return resourceId;
        }

        public List<String> getConflictingTransactions() {
            return new ArrayList<>(conflictingTransactions);
        }

        public Date getConflictTime() {
            return new Date(conflictTime.getTime());
        }
    }

    /**
     * Statistics about the lock manager's operation.
     */
    public static class LockStatistics {
        private final int totalLocks;
        private final int readLocks;
        private final int writeLocks;
        private final int waitingRequests;
        private final int deadlocksDetected;
        private final long averageLockHoldTime;

        public LockStatistics(int totalLocks, int readLocks, int writeLocks,
                int waitingRequests, int deadlocksDetected, long averageLockHoldTime) {
            this.totalLocks = totalLocks;
            this.readLocks = readLocks;
            this.writeLocks = writeLocks;
            this.waitingRequests = waitingRequests;
            this.deadlocksDetected = deadlocksDetected;
            this.averageLockHoldTime = averageLockHoldTime;
        }

        public int getTotalLocks() {
            return totalLocks;
        }

        public int getReadLocks() {
            return readLocks;
        }

        public int getWriteLocks() {
            return writeLocks;
        }

        public int getWaitingRequests() {
            return waitingRequests;
        }

        public int getDeadlocksDetected() {
            return deadlocksDetected;
        }

        public long getAverageLockHoldTime() {
            return averageLockHoldTime;
        }

        @Override
        public String toString() {
            return String.format("LockStatistics{total=%d, read=%d, write=%d, waiting=%d, deadlocks=%d, avgHold=%dms}",
                    totalLocks, readLocks, writeLocks, waitingRequests, deadlocksDetected, averageLockHoldTime);
        }
    }

    // Configuration methods

    public void setLockTimeoutMs(long timeoutMs) {
        this.lockTimeoutMs = timeoutMs;
    }

    public void setMaxLocksPerTransaction(int maxLocks) {
        this.maxLocksPerTransaction = maxLocks;
    }

    public void setDeadlockCheckInterval(long intervalMs) {
        this.deadlockCheckInterval = intervalMs;
        if (deadlockDetectionTimer != null) {
            stopDeadlockDetection();
            startDeadlockDetection();
        }
    }
}
