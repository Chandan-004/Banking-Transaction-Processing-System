-- ============================================================================
-- Banking Transaction Processing Engine - SQL Query Optimization & EXPLAIN Suite
-- Covers All 5 Mandatory Reports (PDF Section 7) + Index Optimization Analysis
-- Compatible with MySQL 8.0+ & H2 (MODE=MySQL)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- REPORT 1: Top 10 Accounts by Transaction Volume
-- Optimization: Replaces OR join (t.source_account_id = a.account_id OR t.destination_account_id = a.account_id)
-- with UNION ALL so MySQL/H2 use index scans on account_id PK instead of full cross-join scan.
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT a.account_id, c.full_name, COUNT(*) AS tx_count, COALESCE(SUM(t.amount), 0) AS total_volume
FROM (
    SELECT source_account_id AS acc_id, amount FROM transaction WHERE source_account_id IS NOT NULL
    UNION ALL
    SELECT destination_account_id AS acc_id, amount FROM transaction WHERE destination_account_id IS NOT NULL
) AS t
INNER JOIN account a ON t.acc_id = a.account_id
INNER JOIN customer c ON a.customer_id = c.customer_id
GROUP BY a.account_id, c.full_name
ORDER BY tx_count DESC, total_volume DESC
LIMIT 10;

-- ----------------------------------------------------------------------------
-- REPORT 2: Failed Transactions Grouped by Reason
-- Uses idx_failed_txn_category (error_category, failed_at DESC)
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT error_category, CAST(failure_reason AS VARCHAR(255)) AS failure_reason, COUNT(*) AS failure_count
FROM failed_transaction
GROUP BY error_category, CAST(failure_reason AS VARCHAR(255))
ORDER BY failure_count DESC;

-- ----------------------------------------------------------------------------
-- REPORT 3: Daily Transaction Amount by Transaction Type
-- Uses idx_txn_type_created (transaction_type, created_at DESC)
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT CAST(created_at AS DATE) AS tx_date, transaction_type, status,
       COUNT(*) AS tx_count, COALESCE(SUM(amount), 0) AS total_amount
FROM transaction
GROUP BY CAST(created_at AS DATE), transaction_type, status
ORDER BY tx_date DESC, total_amount DESC;

-- ----------------------------------------------------------------------------
-- REPORT 4: Accounts with More Than N Transactions
-- Uses UNION ALL + HAVING COUNT(*) > ? for fast per-account aggregation
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT a.account_id, c.full_name, COUNT(*) AS tx_count, COALESCE(SUM(t.amount), 0) AS total_volume
FROM (
    SELECT source_account_id AS acc_id, amount FROM transaction WHERE source_account_id IS NOT NULL
    UNION ALL
    SELECT destination_account_id AS acc_id, amount FROM transaction WHERE destination_account_id IS NOT NULL
) AS t
INNER JOIN account a ON t.acc_id = a.account_id
INNER JOIN customer c ON a.customer_id = c.customer_id
GROUP BY a.account_id, c.full_name
HAVING COUNT(*) > 5
ORDER BY tx_count DESC, total_volume DESC;

-- ----------------------------------------------------------------------------
-- REPORT 5: Complete Transaction History for a Customer
-- Uses idx_account_customer + idx_txn_source_created + idx_txn_dest_created
-- ----------------------------------------------------------------------------
EXPLAIN
SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at
FROM (
    SELECT t.transaction_id, t.source_account_id, t.destination_account_id, t.transaction_type, t.amount, t.status, t.created_at
    FROM transaction t
    INNER JOIN account a ON t.source_account_id = a.account_id
    WHERE a.customer_id = 'CUST-1'
    UNION
    SELECT t.transaction_id, t.source_account_id, t.destination_account_id, t.transaction_type, t.amount, t.status, t.created_at
    FROM transaction t
    INNER JOIN account a ON t.destination_account_id = a.account_id
    WHERE a.customer_id = 'CUST-1'
) AS cust_txns
ORDER BY created_at DESC, transaction_id DESC
LIMIT 50;

-- ----------------------------------------------------------------------------
-- QUERY 6: Account Statement Lookup (Eliminates OR Full-Table Scan)
-- ----------------------------------------------------------------------------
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
