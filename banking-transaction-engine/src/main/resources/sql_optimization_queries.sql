-- ============================================================================
-- Banking Transaction Processing Engine - SQL Query Optimization & EXPLAIN Suite
-- Compatible with MySQL 8.0+ & H2 (MODE=MySQL)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- QUERY 1: Account Statement Lookup (Eliminates OR Full-Table Scan)
-- ----------------------------------------------------------------------------
-- UNOPTIMIZED (OR across two columns disables composite index range scan):
-- EXPLAIN
SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at
FROM transaction
WHERE source_account_id = 'ACC1001' OR destination_account_id = 'ACC1001'
ORDER BY created_at DESC, transaction_id DESC
LIMIT 50;

-- OPTIMIZED (UNION ALL with per-branch index range scans on idx_txn_source_created & idx_txn_dest_created):
EXPLAIN
SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at
FROM (
    (SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at
     FROM transaction
     WHERE source_account_id = 'ACC1001'
     ORDER BY created_at DESC, transaction_id DESC
     LIMIT 50)
    UNION ALL
    (SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at
     FROM transaction
     WHERE destination_account_id = 'ACC1001'
     ORDER BY created_at DESC, transaction_id DESC
     LIMIT 50)
) AS combined_stmt
ORDER BY created_at DESC, transaction_id DESC
LIMIT 50;

-- ----------------------------------------------------------------------------
-- QUERY 2: Transaction Volume & Monetary Aggregation by Type and Status
-- Uses idx_txn_type_created & idx_txn_status_created (avoids SELECT * and full row reads)
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT transaction_type, status, COUNT(*) AS tx_count, COALESCE(SUM(amount), 0) AS total_amount
FROM transaction
GROUP BY transaction_type, status
ORDER BY tx_count DESC;

-- ----------------------------------------------------------------------------
-- QUERY 3: Recent Successful Transactions Joined with Audit Trail
-- Uses idx_txn_status_created + idx_audit_txid for index-assisted nested loop join
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT t.transaction_id, t.transaction_type, t.amount, a.execution_thread, a.duration_ms,
       a.source_balance_after, a.destination_balance_after
FROM transaction t
INNER JOIN transaction_audit a ON t.transaction_id = a.transaction_id
WHERE t.status = 'SUCCESS'
ORDER BY t.created_at DESC
LIMIT 50;

-- ----------------------------------------------------------------------------
-- QUERY 4: Failure Category Diagnostics Summary
-- Uses covering index idx_failed_txn_category (error_category, failed_at DESC)
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT error_category, COUNT(*) AS failure_count
FROM failed_transaction
GROUP BY error_category
ORDER BY failure_count DESC;

-- ----------------------------------------------------------------------------
-- QUERY 5: Worker Thread Throughput & Latency Telemetry
-- Uses idx_audit_thread_time (execution_thread, audited_at DESC)
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT execution_thread, COUNT(*) AS processed_count,
       AVG(duration_ms) AS avg_duration_ms, MAX(duration_ms) AS max_duration_ms
FROM transaction_audit
GROUP BY execution_thread
ORDER BY processed_count DESC;
