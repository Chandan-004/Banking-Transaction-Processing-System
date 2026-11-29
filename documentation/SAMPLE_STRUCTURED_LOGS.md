# Sample Structured Logs (SLF4J + Logback MDC)

**Project:** Banking Transaction Processing System  
**Implementation:** SLF4J 2.0 with Logback Classic  
**Specification Reference:** Section 6.4 & Deliverable 10 of Assignment Document

---

## 1. Structured Log Pattern Breakdown

Every log line emitted by the engine follows a structured format incorporating standard timestamp, thread identifier, log level, logger class, and SLF4J MDC (Mapped Diagnostic Context) attributes:

```
%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} [txId=%X{txId:-NONE} account=%X{account:-NONE} op=%X{op:-NONE} result=%X{result:-NONE} duration=%X{duration:-0}ms errorCategory=%X{errorCategory:-NONE}] - %msg%n
```

### MDC Attribute Definitions:
| Key | Description | Possible Values / Format |
|---|---|---|
| `txId` | Unique business transaction identifier | e.g. `TXN-100234`, `TXN-CONC-7000` |
| `account` | Primary affected bank account ID | e.g. `ACC1001`, `ACC2004` |
| `op` | Operation / transaction type | `DEPOSIT`, `WITHDRAWAL`, `TRANSFER` |
| `thread` | Thread executing the transaction | `main`, `txn-worker-1` .. `txn-worker-20` |
| `result` | High-level transaction outcome | `PENDING`, `SUCCESS`, `FAILED`, `REJECTED` |
| `duration` | Total processing latency in milliseconds | e.g. `2ms`, `18ms` |
| `errorCategory` | Standard error classification for triage | `NONE`, `INSUFFICIENT_FUNDS`, `DUPLICATE_TRANSACTION`, `ACCOUNT_NOT_FOUND`, `ACCOUNT_INACTIVE`, `INVALID_AMOUNT`, `SYSTEM_ERROR` |

---

## 2. Sample Execution Logs

### 2.1 Successful Deposit
```text
2026-11-29 18:40:01.102 [txn-worker-1] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-DEP-101 account=ACC1001 op=DEPOSIT result=SUCCESS duration=12ms errorCategory=NONE] - Transaction [TXN-DEP-101] committed successfully in 12 ms
```

### 2.2 Successful Withdrawal
```text
2026-11-29 18:40:01.125 [txn-worker-2] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-WTH-102 account=ACC1001 op=WITHDRAWAL result=SUCCESS duration=8ms errorCategory=NONE] - Transaction [TXN-WTH-102] committed successfully in 8 ms
```

### 2.3 Successful Account-to-Account Transfer
```text
2026-11-29 18:40:01.148 [txn-worker-3] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-TRF-103 account=ACC1001 op=TRANSFER result=SUCCESS duration=19ms errorCategory=NONE] - Transaction [TXN-TRF-103] committed successfully in 19 ms
```

### 2.4 Failed Transaction: Insufficient Funds (Rollback Path)
```text
2026-11-29 18:40:01.189 [txn-worker-4] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-WTH-104 account=ACC1001 op=WITHDRAWAL result=FAILED duration=3ms errorCategory=INSUFFICIENT_FUNDS] - Transaction [TXN-WTH-104] FAILED: Insufficient balance in account ACC1001. Available: 5000.00, Requested: 12000.00
```

### 2.5 Rejected Transaction: Duplicate Transaction ID (Idempotency Gate)
```text
2026-11-29 18:40:01.210 [txn-worker-1] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-DEP-101 account=ACC1001 op=DEPOSIT result=REJECTED duration=1ms errorCategory=DUPLICATE_TRANSACTION] - Transaction [TXN-DEP-101] DUPLICATE DETECTED: Duplicate transaction ID already processed: TXN-DEP-101
```

### 2.6 Rejected Transaction: Inactive Account
```text
2026-11-29 18:40:01.235 [txn-worker-2] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-WTH-105 account=ACC9999 op=WITHDRAWAL result=REJECTED duration=2ms errorCategory=ACCOUNT_INACTIVE] - Transaction [TXN-WTH-105] REJECTED: Account is not active: ACC9999
```

### 2.7 Rejected Transaction: Validation Gate (Non-Positive Amount)
```text
2026-11-29 18:40:01.250 [txn-worker-3] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-INV-106 account=ACC1001 op=WITHDRAWAL result=REJECTED duration=0ms errorCategory=INVALID_AMOUNT] - Transaction [TXN-INV-106] REJECTED: Transaction amount must be strictly greater than zero
```

### 2.8 Concurrent Execution Trace (Mandatory Race Scenario: ₹10,000 opening balance, concurrent ₹7,000 and ₹5,000 withdrawals)
```text
2026-11-29 18:40:02.301 [txn-worker-1] INFO  c.e.b.s.BankingTransactionEngine [txId=TXN-CONC-7000 account=ACC_MANDATORY op=WITHDRAWAL result=SUCCESS duration=7ms errorCategory=NONE] - Transaction [TXN-CONC-7000] committed successfully in 7 ms
2026-11-29 18:40:02.303 [txn-worker-2] WARN  c.e.b.s.BankingTransactionEngine [txId=TXN-CONC-5000 account=ACC_MANDATORY op=WITHDRAWAL result=FAILED duration=2ms errorCategory=INSUFFICIENT_FUNDS] - Transaction [TXN-CONC-5000] FAILED: Insufficient balance in account ACC_MANDATORY. Available: 3000.00, Requested: 5000.00
```

---

## 3. Confidentiality & Security Guarantee

Per assignment rules:
* Credentials, database passwords, and connection strings are **never** logged.
* Account balances are only logged during business state changes or failure diagnostics; full sensitive account numbers or customer passwords are excluded.
* SLF4J `MDC.clear()` is strictly invoked in the `finally` block of `process()`, guaranteeing zero diagnostic context leakage across pooled worker threads.
