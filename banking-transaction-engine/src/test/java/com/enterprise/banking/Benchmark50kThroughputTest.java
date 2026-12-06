package com.enterprise.banking;

import com.enterprise.banking.benchmark.BenchmarkMetrics;
import com.enterprise.banking.benchmark.ThroughputBenchmarkRunner;
import com.enterprise.banking.benchmark.TransactionWorkloadGenerator;
import com.enterprise.banking.config.DatabaseConnectionManager;
import com.enterprise.banking.dao.impl.AccountDAOImpl;
import com.enterprise.banking.dao.impl.CustomerDAOImpl;
import com.enterprise.banking.dao.impl.TransactionDAOImpl;
import com.enterprise.banking.dto.TransactionRequest;
import com.enterprise.banking.service.BankingTransactionEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("50,000-Transaction Workload & 1/5/10/20 Thread Throughput Benchmark")
class Benchmark50kThroughputTest {

    private DatabaseConnectionManager testConnectionManager;
    private BankingTransactionEngine engine;
    private List<String> accountIds;

    @BeforeEach
    void setUp() throws SQLException {
        String testDbUrl = "jdbc:h2:mem:bench50k_" + UUID.randomUUID() +
                ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
        testConnectionManager = DatabaseConnectionManager.createForTest(testDbUrl, "sa", "");

        AccountDAOImpl accountDAO = new AccountDAOImpl();
        CustomerDAOImpl customerDAO = new CustomerDAOImpl();
        TransactionDAOImpl transactionDAO = new TransactionDAOImpl();
        engine = new BankingTransactionEngine(accountDAO, transactionDAO, testConnectionManager);

        accountIds = ThroughputBenchmarkRunner.initializeSchemaAndAccounts(
                testConnectionManager, customerDAO, accountDAO, 25);
    }

    @AfterEach
    void tearDown() {
        if (testConnectionManager != null) {
            testConnectionManager.close();
        }
    }

    @Test
    @DisplayName("WORKLOAD GENERATOR: Generates exactly 50,000 valid mixed transactions")
    void testGenerate50000Transactions() {
        TransactionWorkloadGenerator generator = new TransactionWorkloadGenerator(accountIds);
        List<TransactionRequest> workload = generator.generateDefault50k("TXN-GEN50K");

        assertEquals(50_000, workload.size());
        long distinctIds = workload.stream().map(TransactionRequest::transactionId).distinct().count();
        assertEquals(50_000, distinctIds, "All 50,000 generated transaction IDs must be unique");
    }

    @Test
    @DisplayName("THROUGHPUT BENCHMARK: Execute 50,000 transactions across 1, 5, 10, and 20 threads with balance conservation")
    void test50kTransactionsAcross1_5_10_20Threads() throws Exception {
        ThroughputBenchmarkRunner runner = new ThroughputBenchmarkRunner(engine, testConnectionManager);
        int[] threadTiers = {1, 5, 10, 20};

        List<BenchmarkMetrics> results = runner.runScalingSuite(
                accountIds, TransactionWorkloadGenerator.DEFAULT_WORKLOAD_SIZE, threadTiers);

        assertEquals(4, results.size());
        for (int i = 0; i < threadTiers.length; i++) {
            BenchmarkMetrics m = results.get(i);
            assertEquals(threadTiers[i], m.threadCount());
            assertEquals(50_000, m.totalTransactions());
            assertEquals(50_000, m.successCount(), "All 50,000 seeded transactions should commit cleanly");
            assertEquals(0, m.failedCount());
            assertEquals(0, m.rejectedCount());
            assertTrue(m.throughputTps() > 0.0, "Measured TPS must be positive");
            assertTrue(m.balanceInvariantVerified(),
                    "Total bank balance must be conserved with zero lost updates for " + m.threadCount() + " threads");
        }
    }
}
