package com.enterprise.banking.dao;

import com.enterprise.banking.model.TransactionRecord;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Plain JDBC Reporting & Analytical DAO with index-optimized SQL queries
 * and EXPLAIN plan inspection support.
 */
public interface ReportingDAO {

    record VolumeSummary(String transactionType, String status, long txCount, BigDecimal totalAmount) {}

    record AuditedTransactionView(String transactionId, String transactionType, BigDecimal amount,
                                     String executionThread, long durationMs,
                                     BigDecimal sourceBalanceAfter, BigDecimal destinationBalanceAfter) {}

    record FailureSummary(String errorCategory, long failureCount) {}

    record ThreadStats(String executionThread, long processedCount, double avgDurationMs, long maxDurationMs) {}

    List<TransactionRecord> getAccountStatementOptimized(Connection conn, String accountId, int limit) throws SQLException;

    List<TransactionRecord> getAccountStatementUnoptimized(Connection conn, String accountId, int limit) throws SQLException;

    List<VolumeSummary> getVolumeSummary(Connection conn) throws SQLException;

    List<AuditedTransactionView> getRecentAuditedTransactions(Connection conn, int limit) throws SQLException;

    List<FailureSummary> getFailureCategorySummary(Connection conn) throws SQLException;

    List<ThreadStats> getThreadThroughputStats(Connection conn) throws SQLException;

    List<String> explainQuery(Connection conn, String sql, Object... params) throws SQLException;
}
