# NovaCore Banking Engine

![NovaCore Logo](documentation/assets/novacore-logo.png)

**A thread-safe Core Java 21 banking engine and clean Tailwind web portal, zero Spring Boot.**

![Java 21 LTS](https://img.shields.io/badge/Java-21%20LTS-0F172A?style=flat-square&logo=openjdk&logoColor=white)
![JDBC HikariCP](https://img.shields.io/badge/JDBC-HikariCP-1D3557?style=flat-square)
![Tailwind CSS](https://img.shields.io/badge/Frontend-Tailwind%20CSS-0F172A?style=flat-square&logo=tailwindcss&logoColor=white)
![H2 and MySQL](https://img.shields.io/badge/Database-H2%20%2F%20MySQL%208-1E293B?style=flat-square)
![42 Tests Passing](https://img.shields.io/badge/Tests-42%20Passing-166534?style=flat-square)

[Start Locally](#start-the-project) · [Frontend Preview](#frontend-preview) · [50k Benchmark](#50000-transaction-benchmark-preview) · [Features](#features) · [Examples](#examples) · [API](#api-endpoints)

---

**NovaCore** is a multi-threaded banking transaction engine built with **Pure Core Java 21**, **Plain JDBC**, and **HikariCP**, paired with a lightweight **HTML + Tailwind CSS + Vanilla JS** web portal.

It runs out of the box with an embedded **H2** database (or **MySQL 8.0+** locally) and lets anyone send transfers, run 1-click safety checks, inspect SQL `EXPLAIN` plans, and benchmark **50,000 transactions** right from `http://localhost:3000`.

![NovaCore Web Portal Preview](documentation/assets/novacore-ui-preview.png)

---

## Start the Project

You only need **Java 21** and **Python 3**. Run the backend and frontend in two separate terminals from the project root folder.

### 1. Start Backend (`http://localhost:8080`)

**Windows (PowerShell):**
```powershell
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

> Wait until you see: `Engine HTTP REST Server listening on port 8080`

### 2. Start Frontend (`http://localhost:3000`)

Open a **second terminal** in the project root folder:

```bash
python -m http.server 3000 --directory frontend
```

*(On Windows, if `python` is not recognized, run `py -m http.server 3000 --directory frontend`.)*

### 3. Open Localhost

- **Web Portal:** [http://localhost:3000](http://localhost:3000)
- **Backend Health Check:** [http://localhost:8080/api/status](http://localhost:8080/api/status)

When both are running, the header badge turns green: **`JAVA 21 ENGINE CONNECTED (PORT 8080)`**.

---

## Frontend Preview

Inside the portal at `http://localhost:3000`, everything is organized into 5 simple sidebar views:

| View | What You Can Do |
|---|---|
| **Home & Accounts** | Check total balance, switch active account card, and follow the 4-step checklist |
| **Send Money** | Execute `Transfer`, `Add Funds`, or `Withdraw` with instant ledger updates |
| **Safety Checks** | Run 1-click checks for double-spend race protection, duplicate blocks, and overdraft rules |
| **Speed Test (50k)** | Run a `1,000` quick test or full `50,000` tx suite across `1 / 5 / 10 / 20` threads |
| **Reports & Audit** | View 5 SQL reports, `EXPLAIN` timings, `transaction_audit` rows, and server logs |

---

## 50,000-Transaction Benchmark Preview

Run the benchmark directly in the browser (**Speed Test**) or from the CLI:

```powershell
cd banking-transaction-engine
java -cp "target/classes;target/lib/*" com.enterprise.banking.benchmark.ThroughputBenchmarkRunner 50000
```

![50k Benchmark CLI Preview](documentation/assets/benchmark-cli.png)

---

## Features

* **Pure Core Java 21:** Built with `HttpServer`, `ThreadPoolExecutor`, `Callable`/`Future`, and `ReentrantLock` (no Spring Boot).
* **ACID Balance Safety:** Explicit JDBC transactions (`setAutoCommit(false)`, `commit`, `rollback`) keep ledgers consistent.
* **Deadlock Prevention:** Deterministic `min -> max` account locking combined with pessimistic `SELECT ... FOR UPDATE`.
* **Idempotency Guard:** Blocks duplicate transaction IDs (`409 Conflict`) to prevent double charging.
* **Zero-Config Database:** Automatically uses embedded H2 when local MySQL (`127.0.0.1:3306`) is offline.
* **SQL Index Optimization:** 10 composite indexes plus `UNION ALL` statement queries verified with `EXPLAIN`.

---

## Architecture Flow

```mermaid
flowchart LR
  UI["Frontend UI\nlocalhost:3000\nHTML + Tailwind + Vanilla JS"] -->|REST JSON| API["Java 21 HttpServer\nlocalhost:8080"]
  API --> POOL["ThreadPoolExecutor\ntxn-worker-1..N"]
  POOL --> LOCK["Ordered ReentrantLock\nIdempotency Gate"]
  LOCK --> JDBC["HikariCP + Plain JDBC\nREAD_COMMITTED"]
  JDBC --> DB[("H2 / MySQL 8.0+\n5 Tables + 10 Indexes")]
```

---

## Examples

### Check Server Status
```bash
curl http://localhost:8080/api/status
```

### Send a Transfer
```bash
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d "{\"transactionId\":\"TXN-1001\",\"sourceAccount\":\"ACC1001\",\"destinationAccount\":\"ACC1002\",\"amount\":250.00,\"type\":\"TRANSFER\"}"
```

### Trigger the Race Condition Test (Rs. 7,000 vs Rs. 5,000 on Rs. 10,000)
```bash
curl -X POST http://localhost:8080/api/race
```

### Run All 42 Automated Tests
```powershell
cd banking-transaction-engine
.\mvnw.cmd test
```
*(macOS / Linux: `./mvnw test`)*

---

## API Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/status` | Server status and active pool connections |
| `GET` | `/api/customers` | List seeded customers |
| `GET` | `/api/accounts` | List accounts and balances |
| `POST` | `/api/transactions` | Process `TRANSFER`, `DEPOSIT`, or `WITHDRAWAL` |
| `POST` | `/api/race` | Run concurrent double-spend race test |
| `POST` | `/api/benchmark` | Run `1 / 5 / 10 / 20` thread throughput benchmark |
| `GET` | `/api/sql-optimization` | Compare `OR` vs `UNION ALL` and view `EXPLAIN` plans |
| `GET` | `/api/reports` | Fetch all 5 SQL reporting aggregations |
| `GET` | `/api/audit-feed` | View persisted `transaction_audit` and `failed_transaction` rows |

---

## Optional: Local MySQL Setup

If you want to connect **MySQL 8.0+** instead of embedded H2:

```bash
cd banking-transaction-engine
cp .env.example .env
```

Update `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in `.env`, execute [schema.sql](banking-transaction-engine/src/main/resources/schema.sql) in `banking_db`, and start the backend.

---

## Project Layout & Documentation

```text
├── banking-transaction-engine/   # Core Java 21 backend, JDBC DAOs, JUnit 5 tests
├── frontend/                     # Pure HTML5, Tailwind CSS, and Vanilla JS portal
└── documentation/                # Architecture diagrams, assets, and sample logs
```

* [Architecture & Design](documentation/ARCHITECTURE_AND_DESIGN.md)
* [Sample Structured Logs](documentation/SAMPLE_STRUCTURED_LOGS.md)
* [SQL Optimization Queries](banking-transaction-engine/src/main/resources/sql_optimization_queries.sql)
