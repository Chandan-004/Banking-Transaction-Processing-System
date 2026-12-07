# Banking Transaction Processing Engine

A reliable, multi-threaded banking engine built in **Core Java 21** and **plain JDBC**. It handles deposits, withdrawals, and account-to-account transfers concurrently without losing updates, double-charging duplicate requests, or letting balances drop below zero.

> **Pure Core Java Architecture:** This project does **not** use Spring Boot. It relies directly on Java 21 concurrency (`ExecutorService`, `Callable`/`Future`, `ReentrantLock`), standard JDBC (`java.sql`), HikariCP connection pooling, SLF4J + Logback logging, and JUnit 5.

---

## Documentation Guide

| Document | What You Will Find Inside |
|---|---|
| **[Architecture & Design](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/documentation/ARCHITECTURE_AND_DESIGN.md)** | How transactions flow through the engine, database table relationships (ERD), locking strategy, idempotency, and error handling. |
| **[Sample Structured Logs](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/documentation/SAMPLE_STRUCTURED_LOGS.md)** | Real log examples showing how every transaction is traced across worker threads using SLF4J MDC. |

---

## Quick Start & How to Run

### Prerequisites
- **Java 21** (JDK 21)
- **Maven** (or use the included Maven wrapper `mvnw.cmd` / `./mvnw`)
- **MySQL 8.0+** *(optional — if local MySQL on port `3306` is not running, the app automatically falls back to an in-memory H2 database in MySQL mode)*

### 1. Configure Environment *(Optional for MySQL)*
Copy the example environment file and update database credentials if using a local MySQL instance:

```bash
cd banking-transaction-engine
cp .env.example .env
```

Default settings live in [`database.properties`](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/banking-transaction-engine/src/main/resources/database.properties). To initialize tables manually in MySQL, run [`schema.sql`](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/banking-transaction-engine/src/main/resources/schema.sql).

### 2. Run the Automated Test Suite
Run all **42 unit, concurrency, idempotency, SQL optimization, 50k throughput, and logging tests**:

```bash
cd banking-transaction-engine
.\mvnw.cmd test
```

### 3. Start the Application & Built-In HTTP Server
Compile the project, copy dependencies into `target/lib`, and start [`BankingTransactionEngineApplication`](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/banking-transaction-engine/src/main/java/com/enterprise/banking/BankingTransactionEngineApplication.java) (listens on port `8080`):

**Windows (PowerShell / CMD):**
```bash
cd banking-transaction-engine
.\mvnw.cmd compile dependency:copy-dependencies "-DoutputDirectory=target/lib"
java -cp "target/classes;target/lib/*" com.enterprise.banking.BankingTransactionEngineApplication
```

**macOS / Linux:**
```bash
cd banking-transaction-engine
./mvnw compile dependency:copy-dependencies -DoutputDirectory=target/lib
java -cp "target/classes:target/lib/*" com.enterprise.banking.BankingTransactionEngineApplication
```

Available HTTP endpoints when running:
- `GET /api/status` — Engine status and active HikariCP connections
- `GET /api/accounts` — View seeded sample accounts and balances
- `POST /api/transactions` — Submit a `DEPOSIT`, `WITHDRAWAL`, or `TRANSFER`
- `POST /api/race` — Run the ₹10,000 concurrent withdrawal race scenario live
- `POST /api/benchmark` — Run a multi-threaded transfer check (`workers`, `count`)
- `GET /api/sql-optimization` — Compare unoptimized vs composite-indexed SQL reporting queries (`EXPLAIN`)

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Java 21 (Immutable `record` DTOs, `switch` expressions) |
| **Database Access** | Plain JDBC (`PreparedStatement`, explicit `commit`/`rollback`) |
| **Connection Pool** | HikariCP (singleton pool, prepared statement caching) |
| **Database** | MySQL 8.0+ (H2 in-memory fallback for zero-setup testing) |
| **Concurrency** | Bounded `ThreadPoolExecutor`, `Callable`/`Future`, `CompletableFuture`, `ReentrantLock` |
| **Logging** | SLF4J + Logback (`AsyncAppender` + MDC context fields) |
| **Testing** | JUnit 5 + AssertJ + H2 in-memory database |

---

## Project Layout

```text
banking-transaction-engine/
├── banking-transaction-engine/
│   ├── src/main/java/com/enterprise/banking/
│   │   ├── benchmark/     # 50,000-tx workload generator and 1/5/10/20-thread throughput runner
│   │   ├── concurrency/   # Thread pool, custom thread names, Callable task, per-account locks
│   │   ├── config/        # .env loader and HikariCP connection manager
│   │   ├── dao/           # Plain JDBC queries for customers, accounts, transactions, audits & reports
│   │   ├── dto/           # Immutable TransactionRequest and TransactionResult records
│   │   ├── exception/     # Domain exceptions mapped to ErrorCategory values
│   │   ├── model/         # Account, Customer, Transaction entities and status enums
│   │   ├── service/       # BankingTransactionEngine (core 7-step lifecycle)
│   │   └── BankingTransactionEngineApplication.java
│   ├── src/main/resources/
│   │   ├── database.properties
│   │   ├── logback.xml
│   │   ├── schema.sql
│   │   └── sql_optimization_queries.sql
│   └── src/test/java/com/enterprise/banking/   # 11 test suites (42 passing tests)
├── frontend/              # Web dashboard UI for transactions, race demo & SQL optimization
└── documentation/
    ├── README.md
    ├── ARCHITECTURE_AND_DESIGN.md
    └── SAMPLE_STRUCTURED_LOGS.md
```

---

## What Has Been Built So Far

- **Database & Configuration:** Normalized 5-table schema (`customer`, `account`, `transaction`, `transaction_audit`, `failed_transaction`) with foreign keys, balance/amount checks, and composite indexes, backed by a HikariCP connection pool and `.env` support.
- **Core Money Movement:** Deposit, Withdrawal, and Transfer workflows inside explicit JDBC transactions (`setAutoCommit(false)` / `commit()` / `rollback()`).
- **Concurrency & Deadlock Prevention:** Bounded worker pool (`ConcurrentTransactionProcessor`), named worker threads (`txn-worker-n`), `Callable`/`Future` execution, in-memory `ReentrantLock` synchronization (`AccountLockManager`), and deterministic `min -> max` lock ordering for transfers.
- **Idempotency & Error Handling:** Two-layer duplicate prevention (application check + database primary key constraint) and custom exceptions (`InsufficientBalanceException`, `AccountNotFoundException`, `AccountInactiveException`, `DuplicateTransactionException`, `InvalidTransactionException`) with autonomous failure persistence.
- **50,000-Transaction Benchmark & SQL Reporting:** Deterministic workload generator (`TransactionWorkloadGenerator`), 1/5/10/20-thread scaling suite (`ThroughputBenchmarkRunner` with P50/P95/P99 latency metrics), and reporting/EXPLAIN optimization queries (`ReportingDAO` & `sql_optimization_queries.sql`).
- **Structured Logging & Performance Tuning:** Asynchronous Logback file logging with full MDC context (`txId`, `account`, `op`, `result`, `duration`, `errorCategory`), non-fair account locking, and pool sizing tuned for up to 20 concurrent workers.
- **Automated Verification:** **42 tests passing** across unit, database rollback, duplicate race, 20-thread concurrency, SQL optimization, 50k throughput, and logging tests.
