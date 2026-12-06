package com.enterprise.banking.dao.impl;

import com.enterprise.banking.dao.ReportingDAO;
import com.enterprise.banking.model.TransactionRecord;
import com.enterprise.banking.model.TransactionStatus;
import com.enterprise.banking.model.TransactionType;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Index-optimized plain JDBC implementation of ReportingDAO.
 */
public class ReportingDAOImpl implements ReportingDAO {

    /**
     * Optimized account statement query:
     * Splits OR predicate into UNION ALL of two index-backed range scans
     * (idx_txn_source_created and idx_txn_dest_created) with per-branch LIMIT pushdown.
     */
    public static final String SQL_ACCOUNT_STATEMENT_OPTIMIZED =
            "SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at " +
            "FROM (" +
            "  (SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at " +
            "   FROM transaction WHERE source_account_id = ? ORDER BY created_at DESC, transaction_id DESC LIMIT ?) " +
            "  UNION ALL " +
            "  (SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at " +
            "   FROM transaction WHERE destination_account_id = ? ORDER BY created_at DESC, transaction_id DESC LIMIT ?) " +
            ") AS combined_stmt " +
            "ORDER BY created_at DESC, transaction_id DESC LIMIT ?";

    /**
     * Unoptimized baseline query (uses OR across two different columns, forcing full table scan).
     */
    public static final String SQL_ACCOUNT_STATEMENT_UNOPTIMIZED =
            "SELECT transaction_id, source_account_id, destination_account_id, transaction_type, amount, status, created_at " +
            "FROM transaction " +
            "WHERE source_account_id = ? OR destination_account_id = ? " +
            "ORDER BY created_at DESC, transaction_id DESC LIMIT ?";

    public static final String SQL_VOLUME_SUMMARY =
            "SELECT transaction_type, status, COUNT(*) AS tx_count, COALESCE(SUM(amount), 0) AS total_amount " +
            "FROM transaction " +
            "GROUP BY transaction_type, status " +
            "ORDER BY tx_count DESC";

    public static final String SQL_RECENT_AUDITED_TRANSACTIONS =
            "SELECT t.transaction_id, t.transaction_type, t.amount, a.execution_thread, a.duration_ms, " +
            "a.source_balance_after, a.destination_balance_after " +
            "FROM transaction t " +
            "INNER JOIN transaction_audit a ON t.transaction_id = a.transaction_id " +
            "WHERE t.status = 'SUCCESS' " +
            "ORDER BY t.created_at DESC LIMIT ?";

    public static final String SQL_FAILURE_SUMMARY =
            "SELECT error_category, COUNT(*) AS failure_count " +
            "FROM failed_transaction " +
            "GROUP BY error_category " +
            "ORDER BY failure_count DESC";

    public static final String SQL_THREAD_THROUGHPUT_STATS =
            "SELECT execution_thread, COUNT(*) AS processed_count, AVG(duration_ms) AS avg_duration_ms, MAX(duration_ms) AS max_duration_ms " +
            "FROM transaction_audit " +
            "GROUP BY execution_thread " +
            "ORDER BY processed_count DESC";

    @Override
    public List<TransactionRecord> getAccountStatementOptimized(Connection conn, String accountId, int limit) throws SQLException {
        List<TransactionRecord> records = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SQL_ACCOUNT_STATEMENT_OPTIMIZED)) {
            stmt.setString(1, accountId);
            stmt.setInt(2, limit);
            stmt.setString(3, accountId);
            stmt.setInt(4, limit);
            stmt.setInt(5, limit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    records.add(mapTransactionRecord(rs));
                }
            }
        }
        return records;
    }

    @Override
    public List<TransactionRecord> getAccountStatementUnoptimized(Connection conn, String accountId, int limit) throws SQLException {
        List<TransactionRecord> records = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SQL_ACCOUNT_STATEMENT_UNOPTIMIZED)) {
            stmt.setString(1, accountId);
            stmt.setString(2, accountId);
            stmt.setInt(3, limit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    records.add(mapTransactionRecord(rs));
                }
            }
        }
        return records;
    }

    @Override
    public List<VolumeSummary> getVolumeSummary(Connection conn) throws SQLException {
        List<VolumeSummary> results = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SQL_VOLUME_SUMMARY);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                results.add(new VolumeSummary(
                        rs.getString("transaction_type"),
                        rs.getString("status"),
                        rs.getLong("tx_count"),
                        rs.getBigDecimal("total_amount")
                ));
            }
        }
        return results;
    }

    @Override
    public List<AuditedTransactionView> getRecentAuditedTransactions(Connection conn, int limit) throws SQLException {
        List<AuditedTransactionView> results = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SQL_RECENT_AUDITED_TRANSACTIONS)) {
            stmt.setInt(1, limit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(new AuditedTransactionView(
                            rs.getString("transaction_id"),
                            rs.getString("transaction_type"),
                            rs.getBigDecimal("amount"),
                            rs.getString("execution_thread"),
                            rs.getLong("duration_ms"),
                            rs.getBigDecimal("source_balance_after"),
                            rs.getBigDecimal("destination_balance_after")
                    ));
                }
            }
        }
        return results;
    }

    @Override
    public List<FailureSummary> getFailureCategorySummary(Connection conn) throws SQLException {
        List<FailureSummary> results = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SQL_FAILURE_SUMMARY);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                results.add(new FailureSummary(
                        rs.getString("error_category"),
                        rs.getLong("failure_count")
                ));
            }
        }
        return results;
    }

    @Override
    public List<ThreadStats> getThreadThroughputStats(Connection conn) throws SQLException {
        List<ThreadStats> results = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SQL_THREAD_THROUGHPUT_STATS);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                results.add(new ThreadStats(
                        rs.getString("execution_thread"),
                        rs.getLong("processed_count"),
                        rs.getDouble("avg_duration_ms"),
                        rs.getLong("max_duration_ms")
                ));
            }
        }
        return results;
    }

    @Override
    public List<String> explainQuery(Connection conn, String sql, Object... params) throws SQLException {
        List<String> planLines = new ArrayList<>();
        String explainSql = "EXPLAIN " + sql;
        try (PreparedStatement stmt = conn.prepareStatement(explainSql)) {
            for (int i = 0; i < params.length; i++) {
                stmt.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = stmt.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int cols = meta.getColumnCount();
                while (rs.next()) {
                    StringBuilder sb = new StringBuilder();
                    for (int c = 1; c <= cols; c++) {
                        if (c > 1) sb.append(" | ");
                        sb.append(meta.getColumnLabel(c)).append("=").append(rs.getObject(c));
                    }
                    planLines.add(sb.toString());
                }
            }
        }
        return planLines;
    }

    private TransactionRecord mapTransactionRecord(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new TransactionRecord(
                rs.getString("transaction_id"),
                rs.getString("source_account_id"),
                rs.getString("destination_account_id"),
                TransactionType.valueOf(rs.getString("transaction_type")),
                rs.getBigDecimal("amount"),
                TransactionStatus.valueOf(rs.getString("status")),
                ts != null ? ts.toLocalDateTime() : null
        );
    }
}
