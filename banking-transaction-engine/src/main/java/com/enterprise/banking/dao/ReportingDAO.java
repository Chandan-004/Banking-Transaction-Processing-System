package com.enterprise.banking.dao;

import com.enterprise.banking.model.TransactionRecord;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Plain JDBC Reporting & Analytical DAO with index-optimized SQL queries
 * covering all 5 required PDF reports and EXPLAIN plan inspection support.
 */
public interface ReportingDAO {

    record VolumeSummary(String transactionType, String status, long txCount, BigDecimal totalAmount) {}

    record AuditedTransactionView(String transactionId, String transactionType, BigDecimal amount,
                                     String executionThread, long durationMs,
                                     BigDecimal sourceBalanceAfter, BigDecimal destinationBalanceAfter) {}

    record FailureSummary(String errorCategory, long failureCount) {}

    record FailedReasonGroup(String errorCategory, String failureReason, long failureCount) {}

    record FailedTransactionView(long failureId, String transactionId, String errorCategory,
                                   String failureReason, String failedAt) {}

    record ThreadStats(String executionThread, long processedCount, double avgDurationMs, long maxDurationMs) {}

    record AccountVolumeReport(String accountId, String customerName, long txCount, BigDecimal totalVolume) {}

    record DailyTypeSummary(String txDate, String transactionType, String status, long txCount, BigDecimal totalAmount) {}

    List<TransactionRecord> getAccountStatementOptimized(Connection conn, String accountId, int limit) throws SQLException;

    List<TransactionRecord> getAccountStatementUnoptimized(Connection conn, String accountId, int limit) throws SQLException;

    List<VolumeSummary> getVolumeSummary(Connection conn) throws SQLException;

    List<AuditedTransactionView> getRecentAuditedTransactions(Connection conn, int limit) throws SQLException;

    List<FailureSummary> getFailureCategorySummary(Connection conn) throws SQLException;

    List<FailedTransactionView> getRecentFailedTransactions(Connection conn, int limit) throws SQLException;

    List<ThreadStats> getThreadThroughputStats(Connection conn) throws SQLException;

    // 5 Mandatory PDF Reports (Section 7)
    List<AccountVolumeReport> getTopAccountsByVolume(Connection conn, int limit) throws SQLException;

    List<FailedReasonGroup> getFailedTransactionsGroupedByReason(Connection conn) throws SQLException;

    List<DailyTypeSummary> getDailyAmountByType(Connection conn) throws SQLException;

    List<AccountVolumeReport> getAccountsWithMoreThanNTxns(Connection conn, long minTxCount) throws SQLException;

    List<TransactionRecord> getCustomerTransactionHistory(Connection conn, String customerId, int limit) throws SQLException;

    List<String> explainQuery(Connection conn, String sql, Object... params) throws SQLException;
}
