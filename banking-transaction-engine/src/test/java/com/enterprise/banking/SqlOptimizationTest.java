package com.enterprise.banking;

import com.enterprise.banking.benchmark.BenchmarkMetrics;
import com.enterprise.banking.benchmark.ThroughputBenchmarkRunner;
import com.enterprise.banking.benchmark.TransactionWorkloadGenerator;
import com.enterprise.banking.config.DatabaseConnectionManager;
import com.enterprise.banking.dao.ReportingDAO;
import com.enterprise.banking.dao.impl.AccountDAOImpl;
import com.enterprise.banking.dao.impl.CustomerDAOImpl;
import com.enterprise.banking.dao.impl.ReportingDAOImpl;
import com.enterprise.banking.dao.impl.TransactionDAOImpl;
import com.enterprise.banking.model.TransactionRecord;
import com.enterprise.banking.service.BankingTransactionEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SQL Query Optimization & EXPLAIN Plan Verification Tests")
class SqlOptimizationTest {

    private DatabaseConnectionManager testConnectionManager;
    private BankingTransactionEngine engine;
    private ReportingDAO reportingDAO;
    private List<String> accountIds;

    @BeforeEach
    void setUp() throws SQLException {
        String testDbUrl = "jdbc:h2:mem:sqlopt_" + UUID.randomUUID() +
                ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
        testConnectionManager = DatabaseConnectionManager.createForTest(testDbUrl, "sa", "");

        AccountDAOImpl accountDAO = new AccountDAOImpl();
        CustomerDAOImpl customerDAO = new CustomerDAOImpl();
        TransactionDAOImpl transactionDAO = new TransactionDAOImpl();
        reportingDAO = new ReportingDAOImpl();
        engine = new BankingTransactionEngine(accountDAO, transactionDAO, testConnectionManager);

        accountIds = ThroughputBenchmarkRunner.initializeSchemaAndAccounts(
                testConnectionManager, customerDAO, accountDAO, 15);
    }

    @AfterEach
    void tearDown() {
        if (testConnectionManager != null) {
            testConnectionManager.close();
        }
    }

    @Test
    @DisplayName("SQL OPTIMIZATION: Optimized UNION ALL statement matches OR query results and uses indexes via EXPLAIN")
    void testOptimizedStatementAndExplainPlan() throws Exception {
        TransactionWorkloadGenerator generator = new TransactionWorkloadGenerator(accountIds, 99L);
        ThroughputBenchmarkRunner runner = new ThroughputBenchmarkRunner(engine, testConnectionManager);
        BenchmarkMetrics metrics = runner.runBenchmark(generator.generate(5_000, "TXN-SQLOPT"), accountIds, 10);
        assertEquals(5_000, metrics.successCount());

        String targetAccount = accountIds.get(0);
        try (Connection conn = testConnectionManager.getConnection()) {
            List<TransactionRecord> unoptimized = reportingDAO.getAccountStatementUnoptimized(conn, targetAccount, 50);
            List<TransactionRecord> optimized = reportingDAO.getAccountStatementOptimized(conn, targetAccount, 50);

            assertFalse(optimized.isEmpty());
            assertEquals(unoptimized.size(), optimized.size());
            assertEquals(
                    unoptimized.stream().map(TransactionRecord::getTransactionId).toList(),
                    optimized.stream().map(TransactionRecord::getTransactionId).toList(),
                    "Optimized UNION ALL query must return identical ordered records as unoptimized OR query"
            );

            List<String> explainPlan = reportingDAO.explainQuery(
                    conn,
                    ReportingDAOImpl.SQL_ACCOUNT_STATEMENT_OPTIMIZED,
                    targetAccount, 50, targetAccount, 50, 50
            );
            assertFalse(explainPlan.isEmpty());
            String fullPlan = String.join("\n", explainPlan).toUpperCase();
            assertTrue(fullPlan.contains("IDX_TXN_SOURCE_CREATED") || fullPlan.contains("IDX_TXN_DEST_CREATED"),
                    "EXPLAIN plan must show composite index usage, got:\n" + fullPlan);

            // Verify all 5 mandatory PDF reports + operational audit/thread queries
            assertFalse(reportingDAO.getVolumeSummary(conn).isEmpty());
            assertFalse(reportingDAO.getRecentAuditedTransactions(conn, 25).isEmpty());
            assertFalse(reportingDAO.getThreadThroughputStats(conn).isEmpty());
            assertNotNull(reportingDAO.getFailureCategorySummary(conn));
            assertNotNull(reportingDAO.getRecentFailedTransactions(conn, 10));

            // Report 1: Top 10 accounts by transaction volume
            var topAccounts = reportingDAO.getTopAccountsByVolume(conn, 10);
            assertEquals(10, topAccounts.size());
            // Report 2: Failed transactions grouped by reason
            assertNotNull(reportingDAO.getFailedTransactionsGroupedByReason(conn));
            // Report 3: Daily transaction amount by transaction type
            assertFalse(reportingDAO.getDailyAmountByType(conn).isEmpty());
            // Report 4: Accounts with more than N transactions
            assertFalse(reportingDAO.getAccountsWithMoreThanNTxns(conn, 10).isEmpty());
            // Report 5: Complete transaction history for a customer
            assertFalse(reportingDAO.getCustomerTransactionHistory(conn, "CUST-BENCH", 25).isEmpty());

            // Verify EXPLAIN plans for 3 important reporting queries
            assertFalse(reportingDAO.explainQuery(conn, ReportingDAOImpl.SQL_TOP_ACCOUNTS_BY_VOLUME, 10).isEmpty());
            assertFalse(reportingDAO.explainQuery(conn, ReportingDAOImpl.SQL_CUSTOMER_TRANSACTION_HISTORY, "CUST-BENCH", "CUST-BENCH", 25).isEmpty());
        }
    }
}
