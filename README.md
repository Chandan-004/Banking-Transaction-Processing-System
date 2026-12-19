# NovaCore Banking Transaction Engine

A multi-threaded commercial banking engine built with **Pure Core Java 21**, **Plain JDBC**, and **HikariCP** (no Spring Boot), paired with a clean **HTML5 + Tailwind CSS + Vanilla JS** web portal (`frontend/`).

Supports atomic transfers, deposits, withdrawals, duplicate-charge protection, concurrent race prevention, 50,000-transaction throughput benchmarking across `1 / 5 / 10 / 20` worker threads, and SQL reporting with `EXPLAIN` plan inspection.

---

## Project Structure

```text
banking-transaction-engine/
├── banking-transaction-engine/   # Core Java 21 + Maven + Plain JDBC backend (Port 8080)
│   ├── src/main/java/com/enterprise/banking/
│   │   ├── benchmark/            # 50,000-tx workload generator & 1/5/10/20 thread runner
│   │   ├── concurrency/          # Bounded ThreadPoolExecutor & ordered account locks
│   │   ├── config/               # HikariCP pool & .env / properties loader
│   │   ├── dao/                  # Plain JDBC DAOs & SQL reporting queries
│   │   ├── dto/                  # Immutable Java 21 records (Request / Result)
│   │   ├── exception/            # Domain exceptions mapped to failure categories
│   │   ├── model/                # Customer, Account, Transaction entities & enums
│   │   └── service/              # Core ACID transaction lifecycle engine
│   └── src/main/resources/       # schema.sql, sql_optimization_queries.sql, logback.xml
├── frontend/                     # Pure Tailwind CSS + Vanilla JS banking UI (Port 3000)
│   ├── index.html
│   ├── css/style.css
│   └── js/app.js
└── documentation/                # Architecture & structured log guides
    ├── ARCHITECTURE_AND_DESIGN.md
    ├── README.md
    └── SAMPLE_STRUCTURED_LOGS.md
```

---

## Prerequisites

- **Java 21 (JDK 21)** installed and available on `PATH` (`java -version`)
- **Python 3** (used to serve the static `frontend/` folder) or any static file server (Live Server, `npx serve`, etc.)
- **MySQL 8.0+** *(optional)*: If MySQL on port `3306` is not running, the backend automatically starts in embedded **H2 MySQL-compatibility mode** with seeded sample accounts so you can run the project immediately with zero database setup.

---

## Quick Start: How to Start the Project

You will run **two terminals** side by side from the repository root (`banking-transaction-engine/`): one for the Java backend and one for the web frontend.

### Step 1: Start the Backend (Port `8080`)

Open **Terminal 1** in the repository root folder:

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

Wait until you see:
```text
Engine HTTP REST Server listening on port 8080
```
*(Note: If you already compiled once and copied `target/lib`, next time you only need the `java -cp ...` line.)*

### Step 2: Start the Frontend (Port `3000`)

Open **Terminal 2** in the repository root folder:

```bash
python -m http.server 3000 --directory frontend
```

*(On some Windows systems, use `py -m http.server 3000 --directory frontend`.)*

### Step 3: Open the Banking Portal

Open your browser and go to:

- **Web App:** `http://localhost:3000`
- **Backend Health Check:** `http://localhost:8080/api/status`

When both servers are running, the top header pill in the web UI turns green and shows **`JAVA 21 ENGINE CONNECTED (PORT 8080)`**.

---

## Using the Web Portal (Step by Step)

1. **Home & Accounts**
   - View total liquidity, switch between the 5 seeded accounts (`ACC1001` through `ACC9999`), and inspect the active account card.
   - Follow the **Quick Client Checklist** at the top to test each core capability.
2. **Send Money**
   - Choose **Transfer**, **Add Funds**, or **Withdraw**, pick a quick recipient, enter an amount, and click **Send Money Now**.
   - Expand **Advanced: Payment Reference ID & Duplicate Check** to test custom transaction IDs or duplicate submissions.
3. **Safety Checks**
   - Click **Run All 6 Safety Checks** (or test individually) to verify:
     - **Double-Spend Protection:** Simultaneous Rs. 7,000 + Rs. 5,000 withdrawals on `ACC_MANDATORY` (Rs. 10,000 balance) let only one succeed so balance never drops below zero.
     - **Duplicate Charge Protection:** Replaying the same transaction ID is rejected (`409 Conflict`).
     - **Automatic Rejection Rules:** Negative amount (`-500`), missing account (`ACC_404`), frozen account (`ACC9999`), and overdraft (`9,99,999`) are all blocked safely.
4. **Speed Test (50k)**
   - Click **Quick Test (1,000)** for an instant throughput check or **Run Full 50k Suite (1/5/10/20)** to benchmark 50,000 transactions across `1`, `5`, `10`, and `20` worker threads with balance-conservation verification.
5. **Reports & Audit**
   - Browse the 5 live SQL reports (**Top Accounts**, **Blocked Reasons**, **Daily Summary**, **Active Accounts**, **Customer History**).
   - Expand **Technical Inspection** to inspect SQL `EXPLAIN` plans, `transaction_audit` / `failed_transaction` records, and live server logs.

---

## Running Tests & CLI Benchmarks

### Run the Full Automated Test Suite

**Windows (PowerShell):**
```powershell
cd banking-transaction-engine
.\mvnw.cmd test
```

**macOS / Linux:**
```bash
cd banking-transaction-engine
./mvnw test
```

### Run the 50,000-Transaction Benchmark CLI Directly

From inside `banking-transaction-engine/` (after compiling and copying dependencies):

**Windows (PowerShell):**
```powershell
java -cp "target/classes;target/lib/*" com.enterprise.banking.benchmark.ThroughputBenchmarkRunner 50000
```

**macOS / Linux:**
```bash
java -cp "target/classes:target/lib/*" com.enterprise.banking.benchmark.ThroughputBenchmarkRunner 50000
```

This runs 50,000 transactions across `1`, `5`, `10`, and `20` threads, prints `TPS` and `P50 / P95 / P99` latencies, verifies the balance invariant (`PASS`), and outputs before/after SQL `EXPLAIN` timings.

---

## Optional: Using Local MySQL Instead of Embedded H2

By default, the backend uses embedded H2 if MySQL is not listening on `127.0.0.1:3306`. To use MySQL 8.0+:

1. Create a database named `banking_db` and run [schema.sql](banking-transaction-engine/src/main/resources/schema.sql).
2. Copy the example environment config and update your credentials:
   ```bash
   cd banking-transaction-engine
   cp .env.example .env
   ```
3. Edit `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in `.env` (or [database.properties](banking-transaction-engine/src/main/resources/database.properties)), then start the backend normally.

---

## Backend REST API Endpoints (`http://localhost:8080`)

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/status` | Engine runtime info, isolation level, and HikariCP connection count |
| `GET` | `/api/customers` | List seeded customers |
| `GET` | `/api/accounts` | List accounts and live balances |
| `POST` | `/api/transactions` | Execute `TRANSFER`, `DEPOSIT`, or `WITHDRAWAL` |
| `POST` | `/api/race` | Run repeatable concurrent Rs. 7,000 vs Rs. 5,000 race test |
| `POST` | `/api/benchmark` | Run single-tier or `1/5/10/20` scaling benchmark (`mode: "single" \| "suite"`) |
| `GET` | `/api/sql-optimization` | Compare unoptimized `OR` scan vs `UNION ALL` + 3 `EXPLAIN` plans |
| `GET` | `/api/reports` | Fetch all 5 SQL reporting aggregations (`minTxns`, `customerId`) |
| `GET` | `/api/audit-feed` | Inspect recent `transaction_audit` and `failed_transaction` rows |

---

## Further Reading

- [Architecture & Design](documentation/ARCHITECTURE_AND_DESIGN.md)
- [Sample Structured Logs](documentation/SAMPLE_STRUCTURED_LOGS.md)
- [SQL Optimization Queries](banking-transaction-engine/src/main/resources/sql_optimization_queries.sql)
