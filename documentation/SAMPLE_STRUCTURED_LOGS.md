# Sample Structured Logs

The engine uses **SLF4J + Logback** to emit structured, easy-to-trace logs for every transaction. Business audit records live in the database (`transaction_audit` and `failed_transaction`), while runtime logs help engineers trace execution latency, worker threads, and failures.

To avoid slowing down worker threads during heavy load, console logs write synchronously while file logs (`logs/banking-engine.log`) write asynchronously via Logback's `AsyncAppender`.

---

## 1. How to Read a Log Line

Log format configured in [`logback.xml`](file:///c:/Users/chand/OneDrive/Desktop/banking-transaction-engine/banking-transaction-engine/src/main/resources/logback.xml):

```text
TIMESTAMP [THREAD] LEVEL LOGGER [txId=... account=... op=... result=... duration=...ms errorCategory=...] - MESSAGE
```

| Field | What It Means | Example Values |
|---|---|---|
| `txId` | Unique ID of the incoming transaction | `TXN-100234`, `TXN-CONC-7000` |
| `account` | Primary account involved | `ACC1001`, `ACC_MANDATORY` |
| `op` | Operation type | `DEPOSIT`, `WITHDRAWAL`, `TRANSFER` |
| `result` | Final outcome | `SUCCESS`, `FAILED`, `REJECTED` |
| `duration` | Total processing time (ms) | `3ms`, `19ms` |
| `errorCategory` | Standard failure/rejection code | `NONE`, `INSUFFICIENT_FUNDS`, `DUPLICATE_TRANSACTION`, `ACCOUNT_INACTIVE`, `INVALID_AMOUNT` |

---

## 2. Sample Log Outputs

### Successful Operations (`INFO`)

**Deposit:**
```text
2026-11-29 18:40:01.102 [txn-worker-1] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-DEP-101 account=ACC1001 op=DEPOSIT result=SUCCESS duration=12ms errorCategory=NONE] - Transaction [TXN-DEP-101] committed successfully in 12 ms
```

**Withdrawal:**
```text
2026-11-29 18:40:01.125 [txn-worker-2] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-WTH-102 account=ACC1001 op=WITHDRAWAL result=SUCCESS duration=8ms errorCategory=NONE] - Transaction [TXN-WTH-102] committed successfully in 8 ms
```

**Transfer:**
```text
2026-11-29 18:40:01.148 [txn-worker-3] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-TRF-103 account=ACC1001 op=TRANSFER result=SUCCESS duration=19ms errorCategory=NONE] - Transaction [TXN-TRF-103] committed successfully in 19 ms
```

### Failures & Rejections (`WARN`)

**Insufficient Funds (Rolled Back):**
```text
2026-11-29 18:40:01.189 [txn-worker-4] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-WTH-104 account=ACC1001 op=WITHDRAWAL result=FAILED duration=3ms errorCategory=INSUFFICIENT_FUNDS] - Transaction [TXN-WTH-104] FAILED: Insufficient balance in account ACC1001. Available: 5000.00, Requested: 12000.00
```

**Duplicate Transaction ID (Idempotency Check):**
```text
2026-11-29 18:40:01.210 [txn-worker-1] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-DEP-101 account=ACC1001 op=DEPOSIT result=REJECTED duration=1ms errorCategory=DUPLICATE_TRANSACTION] - Transaction [TXN-DEP-101] DUPLICATE DETECTED: Duplicate transaction ID already processed: TXN-DEP-101
```

**Inactive Account:**
```text
2026-11-29 18:40:01.235 [txn-worker-2] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-WTH-105 account=ACC9999 op=WITHDRAWAL result=REJECTED duration=2ms errorCategory=ACCOUNT_INACTIVE] - Transaction [TXN-WTH-105] REJECTED: Account is not active: ACC9999
```

**Invalid Amount:**
```text
2026-11-29 18:40:01.250 [txn-worker-3] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-INV-106 account=ACC1001 op=WITHDRAWAL result=REJECTED duration=0ms errorCategory=INVALID_AMOUNT] - Transaction [TXN-INV-106] REJECTED: Transaction amount must be strictly greater than zero
```

### Concurrent Race Scenario Trace
When `ACC_MANDATORY` has ₹10,000 and two threads request ₹7,000 and ₹5,000 simultaneously, one succeeds and the second fails safely:

```text
2026-11-29 18:40:02.301 [txn-worker-1] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-CONC-7000 account=ACC_MANDATORY op=WITHDRAWAL result=SUCCESS duration=7ms errorCategory=NONE] - Transaction [TXN-CONC-7000] committed successfully in 7 ms
2026-11-29 18:40:02.303 [txn-worker-2] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-CONC-5000 account=ACC_MANDATORY op=WITHDRAWAL result=FAILED duration=2ms errorCategory=INSUFFICIENT_FUNDS] - Transaction [TXN-CONC-5000] FAILED: Insufficient balance in account ACC_MANDATORY. Available: 3000.00, Requested: 5000.00
```

---

## 3. Privacy & Thread Safety

- **No Secrets Logged:** Passwords, database credentials, and connection strings are never written to logs.
- **No Thread Context Leaks:** `MDC.clear()` always runs in a `finally` block so a worker thread never carries leftover `txId` or `account` context into the next task.
