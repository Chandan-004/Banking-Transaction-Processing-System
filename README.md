<h1 align="center">NovaCore Banking Engine</h1>

<p align="center">
  <b>A fast, thread-safe Core Java 21 banking engine and clean Tailwind web portal.</b>
</p>

<p align="center">
  <a href="#start-the-project">Start Locally</a> ·
  <a href="#features">Features</a> ·
  <a href="#examples">Examples</a> ·
  <a href="#api-endpoints">API</a> ·
  <a href="#documentation">Docs</a>
</p>

---

**NovaCore** is a multi-threaded banking transaction system built with **Pure Core Java 21**, **Plain JDBC**, and **HikariCP** (no Spring Boot), paired with a lightweight **HTML + Tailwind CSS + Vanilla JS** web portal.

It processes transfers, deposits, and withdrawals safely under high concurrency, prevents double spending and duplicate payments, and works out of the box with an embedded **H2** database (or **MySQL 8.0+** if running locally).

---

## Start the Project

You only need **Java 21** and **Python 3** (to serve the frontend). Run the backend and frontend in two separate terminals from the project root folder.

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

> Wait until the terminal prints: `Engine HTTP REST Server listening on port 8080`

### 2. Start Frontend (`http://localhost:3000`)

Open a **second terminal** in the project root folder and run:

```bash
python -m http.server 3000 --directory frontend
```

*(On Windows, if `python` is not found, use `py -m http.server 3000 --directory frontend`.)*

### 3. Open in Browser

- **Banking Web App:** [http://localhost:3000](http://localhost:3000)
- **Backend Health Check:** [http://localhost:8080/api/status](http://localhost:8080/api/status)

When both are running, the header badge in the web app turns green: **`JAVA 21 ENGINE CONNECTED (PORT 8080)`**.

---

## Features

* **Zero Spring Boot:** Pure Core Java 21 standard library (`ExecutorService`, `ThreadPoolExecutor`, `HttpServer`, `ReentrantLock`).
* **ACID Money Movement:** Explicit JDBC transactions (`commit` / `rollback`) for transfers, deposits, and withdrawals.
* **Deadlock & Race Protection:** Deterministic account lock ordering (`min -> max`) plus pessimistic `FOR UPDATE` locking.
* **Duplicate Payment Guard:** Rejects replayed transaction IDs (`409 Conflict`) so customers are never charged twice.
* **Zero Setup Database:** Uses embedded H2 automatically, or connects to MySQL 8.0+ on port `3306`.
* **1-Click Client Safety Checks:** Test race conditions, duplicate blocks, negative amounts, frozen accounts, and overdrafts in the browser.
* **50,000-Transaction Benchmark:** Compare `1`, `5`, `10`, and `20` worker threads with live TPS and latency metrics.
* **SQL Reports & EXPLAIN Plans:** View 5 live database reports and query index optimization timings.

---

## Examples

### Check Backend Health
```bash
curl http://localhost:8080/api/status
```

### Send a Transfer via API
```bash
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d "{\"transactionId\":\"TXN-1001\",\"sourceAccount\":\"ACC1001\",\"destinationAccount\":\"ACC1002\",\"amount\":250.00,\"type\":\"TRANSFER\"}"
```

### Run the Concurrency Race Test (Rs. 7,000 vs Rs. 5,000 on Rs. 10,000)
```bash
curl -X POST http://localhost:8080/api/race
```

### Run the Automated Test Suite
```powershell
cd banking-transaction-engine
.\mvnw.cmd test
```
*(macOS / Linux: `./mvnw test`)*

### Run the 50,000-Transaction Benchmark CLI
```powershell
cd banking-transaction-engine
java -cp "target/classes;target/lib/*" com.enterprise.banking.benchmark.ThroughputBenchmarkRunner 50000
```
*(macOS / Linux: replace `;` with `:` in `-cp`)*

---

## API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/status` | Server status and active pool connections |
| `GET` | `/api/customers` | List customers |
| `GET` | `/api/accounts` | List accounts and balances |
| `POST` | `/api/transactions` | Process `TRANSFER`, `DEPOSIT`, or `WITHDRAWAL` |
| `POST` | `/api/race` | Run concurrent double-spend race check |
| `POST` | `/api/benchmark` | Run `1 / 5 / 10 / 20` thread throughput benchmark |
| `GET` | `/api/sql-optimization` | Compare `OR` vs `UNION ALL` and view `EXPLAIN` plans |
| `GET` | `/api/reports` | Fetch all 5 SQL reporting summaries |
| `GET` | `/api/audit-feed` | View persisted audit and failure records |

---

## Optional: MySQL Setup

If you prefer local **MySQL 8.0+** instead of embedded H2:

```bash
cd banking-transaction-engine
cp .env.example .env
```

Update `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in `.env`, load [schema.sql](banking-transaction-engine/src/main/resources/schema.sql) into `banking_db`, and restart the backend.

---

## Project Layout & Documentation

```text
├── banking-transaction-engine/   # Java 21 backend, JDBC DAOs, tests, SQL scripts
├── frontend/                     # HTML5, Tailwind CSS, and Vanilla JS web portal
└── documentation/                # Detailed architecture and log samples
```

* [Architecture & Design](documentation/ARCHITECTURE_AND_DESIGN.md)
* [Sample Structured Logs](documentation/SAMPLE_STRUCTURED_LOGS.md)
* [SQL Optimization Queries](banking-transaction-engine/src/main/resources/sql_optimization_queries.sql)
