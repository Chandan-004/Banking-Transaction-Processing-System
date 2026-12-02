# Architecture & Design

This document explains how the banking engine is structured, how its five database tables fit together, and how it keeps balances accurate when many threads modify the same accounts at once.

---

## 1. End-to-End Request Flow

Every deposit, withdrawal, and transfer passes through a predictable 7-step lifecycle:

```text
Incoming Request (ATM / Web / Mobile / Simulator)
        │
        ▼
[1. Thread Pool]     ConcurrentTransactionProcessor (1, 5, 10, or 20 worker threads)
        │            Acquires per-account ReentrantLock (sorted min -> max for transfers)
        ▼
[2. Validate]        Checks transaction ID, type, and positive amount -> REJECTED if invalid
        │
        ▼
[3. Idempotency]     Checks if transactionId already exists -> REJECTED if duplicate
        │
        ▼
[4. Lock DB Rows]    Starts JDBC transaction and runs SELECT ... FOR UPDATE
        │            (Locks lower account ID first on transfers to avoid deadlocks)
        ▼
[5. Update Balance]  Debits/credits accounts in memory & DB -> FAILED if balance too low
        │
        ▼
[6. Audit & Commit]  Writes transaction + transaction_audit rows, then calls conn.commit()
        │            (On any error, calls conn.rollback() and logs to failed_transaction)
        ▼
[7. Respond]         Returns SUCCESS, FAILED, or REJECTED + updates structured logs
```

**Core Rule:** A `SUCCESS` result is returned **only after** the database commit finishes cleanly. If anything goes wrong partway through, all balance updates are rolled back.

---

## 2. Database Schema (5 Tables)

The relational schema in [`schema.sql`](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/banking-transaction-engine/src/main/resources/schema.sql) uses five normalized InnoDB tables:

```text
+------------------+         +-------------------------+
|     customer     |         |         account         |
+------------------+         +-------------------------+
| PK customer_id   |<──1:N───| PK account_id           |
|    full_name     |         | FK customer_id          |
|    email (UNIQUE)|         |    balance (CHECK >= 0) |
|    phone_number  |         |    currency             |
|    created_at    |         |    status (ACTIVE/etc.) |
+------------------+         |    version              |
                             +-------------------------+
                                          │
                              source / destination
                                          ▼
                             +-------------------------+
                             |       transaction       |
                             +-------------------------+
                             | PK transaction_id       |
                             | FK source_account_id    |
                             | FK destination_account_id|
                             |    transaction_type     |
                             |    amount (CHECK > 0)   |
                             |    status               |
                             +-------------------------+
                                    │             │
                  ┌─────────────────┘             └─────────────────┐
                  ▼                                                 ▼
+-----------------------------------+             +-----------------------------------+
|         transaction_audit         |             |        failed_transaction         |
+-----------------------------------+             +-----------------------------------+
| PK audit_id                       |             | PK failure_id                     |
| FK transaction_id                 |             | FK transaction_id                 |
|    source_balance_before / after  |             |    error_category                 |
|    dest_balance_before / after    |             |    failure_reason                 |
|    execution_thread               |             |    failed_at                      |
|    duration_ms                    |             +-----------------------------------+
+-----------------------------------+
```

### Why Each Table Exists
- **`customer`:** Stores customer profile details.
- **`account`:** Holds current balance and account status (`ACTIVE`, `SUSPENDED`, `CLOSED`). Enforces `balance >= 0.00` at the database level.
- **`transaction`:** Records every attempt (`SUCCESS`, `FAILED`, or `REJECTED`). Its primary key (`transaction_id`) guarantees no duplicate transaction ID can ever be inserted twice.
- **`transaction_audit`:** Stores before/after balances, the worker thread name, and execution time for completed transactions.
- **`failed_transaction`:** Captures failure categories and human-readable reasons for troubleshooting, even when the money movement itself rolled back.

---

## 3. How Concurrency & Balance Safety Work

When multiple threads hit the same account simultaneously (for example, ₹7,000 and ₹5,000 concurrent withdrawals against a ₹10,000 balance), two layers of protection work together:

1. **In-Memory Account Locking (`AccountLockManager`):**
   Before opening a database transaction, the worker acquires a non-fair `ReentrantLock` mapped to that account ID in a `ConcurrentHashMap`. Non-fair locking keeps throughput high under heavy contention while serializing competing threads on the same account.
2. **Database Pessimistic Locking (`SELECT ... FOR UPDATE`):**
   Inside the JDBC transaction, `AccountDAO.findByIdForUpdate()` locks the database row until `commit()` or `rollback()`. Even across separate connections, two transactions cannot read stale balances or overwrite each other's updates.
3. **Deterministic Lock Ordering for Transfers:**
   If Thread 1 transfers from `ACC_A -> ACC_B` while Thread 2 transfers `ACC_B -> ACC_A`, naive locking would deadlock. Both `AccountLockManager.executeWithDualLocks()` and `BankingTransactionEngine` sort the two account IDs lexicographically (`min -> max`) and always lock the smaller ID first, making circular deadlocks impossible.
4. **Bounded Thread Pool (`ConcurrentTransactionProcessor`):**
   Uses a fixed `ThreadPoolExecutor` backed by a bounded `ArrayBlockingQueue` and `CallerRunsPolicy`. If incoming requests spike faster than workers can clear them, backpressure slows the caller down instead of crashing the JVM with out-of-memory errors.

---

## 4. Reliability: Transactions, Idempotency & Exceptions

### Atomic Rollbacks & Failure Tracking
If an error occurs inside a transaction (such as insufficient funds), `conn.rollback()` restores account balances to their exact pre-transaction values. Afterwards, `recordRejectionOrFailure()` uses a fresh connection to record the failure in `failed_transaction` so diagnostic evidence is never erased by the rollback.

### Two-Step Idempotency
A repeated `transactionId` must never modify a balance twice:
1. **Application Check:** `TransactionDAO.isDuplicate()` queries the `transaction` table before starting monetary work.
2. **Database Constraint:** If two identical requests pass the check in the same millisecond, the primary key on `transaction(transaction_id)` rejects the second insert, triggering a rollback and returning `REJECTED`.

### Custom Domain Exceptions
All business errors extend `BankingException` and carry an `ErrorCategory` for clean audit reporting:

| Exception | Error Category | Result Status | What Happens |
|---|---|---|---|
| `InsufficientBalanceException` | `INSUFFICIENT_FUNDS` | `FAILED` | Balance rolled back; logged in `failed_transaction`. |
| `AccountNotFoundException` | `ACCOUNT_NOT_FOUND` | `REJECTED` | Rejected before balance updates. |
| `AccountInactiveException` | `ACCOUNT_INACTIVE` | `REJECTED` | Rejected because account is `SUSPENDED` or `CLOSED`. |
| `DuplicateTransactionException` | `DUPLICATE_TRANSACTION` | `REJECTED` | Rejected immediately; zero balance impact. |
| `InvalidTransactionException` | `INVALID_TRANSACTION` / `INVALID_AMOUNT` | `REJECTED` | Rejected at validation gate (null ID, non-positive amount, self-transfer). |

---

## 5. Key Code Components

| Component | Package | Responsibility |
|---|---|---|
| `BankingTransactionEngine` | `service` | Coordinates validation, idempotency, locking, balance updates, audits, and rollbacks. |
| `ConcurrentTransactionProcessor` | `concurrency` | Manages the bounded worker pool (`submit`, `submitCallable`, `invokeAll`, `processBatch`, `close`). |
| `AccountLockManager` | `concurrency` | Per-account `ReentrantLock` synchronization and sorted dual locks for transfers. |
| `TransactionTask` & `CustomThreadFactory` | `concurrency` | `Callable<TransactionResult>` wrapper and named worker threads (`txn-worker-n`). |
| `DatabaseConnectionManager` | `config` | Singleton HikariCP pool configured from `.env` and `database.properties`. |
| `AccountDAO`, `TransactionDAO`, `CustomerDAO` | `dao` | Plain JDBC queries using parameterized `PreparedStatement`s. |
| `TransactionRequest` & `TransactionResult` | `dto` | Immutable Java 21 `record` objects safely shared across threads. |
