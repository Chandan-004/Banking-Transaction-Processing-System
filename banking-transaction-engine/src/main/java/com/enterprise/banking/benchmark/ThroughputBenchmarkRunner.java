package com.enterprise.banking.benchmark;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.enterprise.banking.concurrency.ConcurrentTransactionProcessor;
import com.enterprise.banking.config.DatabaseConnectionManager;
import com.enterprise.banking.dao.AccountDAO;
import com.enterprise.banking.dao.CustomerDAO;
import com.enterprise.banking.dao.ReportingDAO;
import com.enterprise.banking.dao.TransactionDAO;
import com.enterprise.banking.dao.impl.AccountDAOImpl;
import com.enterprise.banking.dao.impl.CustomerDAOImpl;
import com.enterprise.banking.dao.impl.ReportingDAOImpl;
import com.enterprise.banking.dao.impl.TransactionDAOImpl;
import com.enterprise.banking.dto.TransactionRequest;
import com.enterprise.banking.dto.TransactionResult;
import com.enterprise.banking.model.Account;
import com.enterprise.banking.model.AccountStatus;
import com.enterprise.banking.model.Customer;
import com.enterprise.banking.model.TransactionType;
import com.enterprise.banking.service.BankingTransactionEngine;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Future;

/**
 * Benchmarks BankingTransactionEngine throughput across configurable worker thread counts
 * (default: 1, 5, 10, 20 threads) with 50,000 transactions and verifies balance conservation.
 */
public class ThroughputBenchmarkRunner {

    public static final int[] DEFAULT_THREAD_TIERS = {1, 5, 10, 20};

    private final BankingTransactionEngine engine;
    private final DatabaseConnectionManager connectionManager;

    public ThroughputBenchmarkRunner(BankingTransactionEngine engine, DatabaseConnectionManager connectionManager) {
        this.engine = Objects.requireNonNull(engine, "engine cannot be null");
        this.connectionManager = Objects.requireNonNull(connectionManager, "connectionManager cannot be null");
    }

    /**
     * Runs the full multi-thread scaling suite across {1, 5, 10, 20} threads.
     */
    public List<BenchmarkMetrics> runScalingSuite(List<String> accountIds, int txCountPerTier, int[] threadTiers)
            throws Exception {
        List<BenchmarkMetrics> suiteResults = new ArrayList<>(threadTiers.length);
        for (int threads : threadTiers) {
            String runPrefix = "TXN-T" + threads + "-" + System.nanoTime();
            TransactionWorkloadGenerator generator = new TransactionWorkloadGenerator(accountIds, 42L + threads);
            List<TransactionRequest> workload = generator.generate(txCountPerTier, runPrefix);
            suiteResults.add(runBenchmark(workload, accountIds, threads));
        }
        return suiteResults;
    }

    /**
     * Executes {@code requests} using exactly {@code threadCount} worker threads and computes
     * throughput, latency percentiles, and balance conservation invariants.
     */
    public BenchmarkMetrics runBenchmark(List<TransactionRequest> requests, List<String> accountIds, int threadCount)
            throws Exception {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("requests cannot be empty");
        }
        if (threadCount <= 0) {
            throw new IllegalArgumentException("threadCount must be positive");
        }

        BigDecimal initialTotalBalance = fetchTotalBalance(accountIds);
        int totalTx = requests.size();
        long[] latenciesNs = new long[totalTx];

        // Suppress per-transaction INFO logging during high-volume benchmark so stdout sync I/O doesn't distort TPS
        Logger engineLogger = (Logger) LoggerFactory.getLogger(BankingTransactionEngine.class);
        Level previousLevel = engineLogger.getLevel();
        engineLogger.setLevel(Level.WARN);

        int successCount = 0;
        int failedCount = 0;
        int rejectedCount = 0;
        BigDecimal netDeposited = BigDecimal.ZERO;
        BigDecimal netWithdrawn = BigDecimal.ZERO;

        long startNs;
        long endNs;

        int queueCapacity = Math.max(1024, totalTx + 128);
        try (ConcurrentTransactionProcessor processor =
                     new ConcurrentTransactionProcessor(engine, threadCount, queueCapacity)) {

            List<Future<TransactionResult>> futures = new ArrayList<>(totalTx);
            startNs = System.nanoTime();

            for (int i = 0; i < totalTx; i++) {
                final int idx = i;
                final TransactionRequest req = requests.get(i);
                futures.add(processor.submit(() -> {
                    long t0 = System.nanoTime();
                    TransactionResult res = processWithLocks(processor, req);
                    latenciesNs[idx] = System.nanoTime() - t0;
                    return res;
                }));
            }

            for (int i = 0; i < totalTx; i++) {
                TransactionResult res = futures.get(i).get();
                TransactionRequest req = requests.get(i);
                if (res.isSuccess()) {
                    successCount++;
                    if (req.type() == TransactionType.DEPOSIT) {
                        netDeposited = netDeposited.add(req.amount());
                    } else if (req.type() == TransactionType.WITHDRAWAL) {
                        netWithdrawn = netWithdrawn.add(req.amount());
                    }
                } else if (res.isFailed()) {
                    failedCount++;
                } else {
                    rejectedCount++;
                }
            }

            endNs = System.nanoTime();
        } finally {
            engineLogger.setLevel(previousLevel);
        }

        long totalDurationNs = Math.max(1L, endNs - startNs);
        long totalDurationMs = totalDurationNs / 1_000_000L;
        double throughputTps = totalTx / (totalDurationNs / 1_000_000_000.0);

        Arrays.sort(latenciesNs);
        double avgLatencyMs = Arrays.stream(latenciesNs).average().orElse(0.0) / 1_000_000.0;
        double p50LatencyMs = percentileMs(latenciesNs, 50.0);
        double p95LatencyMs = percentileMs(latenciesNs, 95.0);
        double p99LatencyMs = percentileMs(latenciesNs, 99.0);

        BigDecimal expectedFinalBalance = initialTotalBalance.add(netDeposited).subtract(netWithdrawn);
        BigDecimal actualFinalBalance = fetchTotalBalance(accountIds);
        boolean invariantOk = expectedFinalBalance.compareTo(actualFinalBalance) == 0 && !hasNegativeBalance(accountIds);

        return new BenchmarkMetrics(
                threadCount,
                totalTx,
                successCount,
                failedCount,
                rejectedCount,
                totalDurationMs,
                throughputTps,
                avgLatencyMs,
                p50LatencyMs,
                p95LatencyMs,
                p99LatencyMs,
                initialTotalBalance,
                expectedFinalBalance,
                actualFinalBalance,
                invariantOk
        );
    }

    private TransactionResult processWithLocks(ConcurrentTransactionProcessor processor, TransactionRequest req) {
        return switch (req.type()) {
            case DEPOSIT -> {
                String targetId = req.destinationAccount() != null ? req.destinationAccount() : req.sourceAccount();
                yield processor.getLockManager().executeWithLock(targetId, () -> engine.process(req));
            }
            case WITHDRAWAL -> processor.getLockManager().executeWithLock(req.sourceAccount(), () -> engine.process(req));
            case TRANSFER -> processor.getLockManager().executeWithDualLocks(
                    req.sourceAccount(), req.destinationAccount(), () -> engine.process(req));
        };
    }

    private BigDecimal fetchTotalBalance(List<String> accountIds) throws SQLException {
        String placeholders = String.join(",", accountIds.stream().map(id -> "?").toList());
        String sql = "SELECT COALESCE(SUM(balance), 0.00) FROM account WHERE account_id IN (" + placeholders + ")";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < accountIds.size(); i++) {
                stmt.setString(i + 1, accountIds.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    private boolean hasNegativeBalance(List<String> accountIds) throws SQLException {
        String placeholders = String.join(",", accountIds.stream().map(id -> "?").toList());
        String sql = "SELECT COUNT(*) FROM account WHERE account_id IN (" + placeholders + ") AND balance < 0";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < accountIds.size(); i++) {
                stmt.setString(i + 1, accountIds.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    private static double percentileMs(long[] sortedNs, double percentile) {
        if (sortedNs.length == 0) return 0.0;
        int idx = (int) Math.ceil((percentile / 100.0) * sortedNs.length) - 1;
        idx = Math.max(0, Math.min(sortedNs.length - 1, idx));
        return sortedNs[idx] / 1_000_000.0;
    }

    /**
     * Standalone CLI benchmark entry point:
     * Generates 50,000 transactions and benchmarks 1, 5, 10, and 20 worker threads,
     * followed by SQL EXPLAIN & Before/After optimization verification.
     */
    public static void main(String[] args) throws Exception {
        int txCount = args.length > 0 ? Integer.parseInt(args[0]) : TransactionWorkloadGenerator.DEFAULT_WORKLOAD_SIZE;
        String dbUrl = "jdbc:h2:mem:bench_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
        DatabaseConnectionManager cm = DatabaseConnectionManager.createForTest(dbUrl, "sa", "");

        try {
            AccountDAO accountDAO = new AccountDAOImpl();
            CustomerDAO customerDAO = new CustomerDAOImpl();
            TransactionDAO transactionDAO = new TransactionDAOImpl();
            ReportingDAO reportingDAO = new ReportingDAOImpl();
            BankingTransactionEngine engine = new BankingTransactionEngine(accountDAO, transactionDAO, cm);

            List<String> accountIds = initializeSchemaAndAccounts(cm, customerDAO, accountDAO, 25);
            ThroughputBenchmarkRunner runner = new ThroughputBenchmarkRunner(engine, cm);

            System.out.println("===================================================================================================================================");
            System.out.printf("BANKING ENGINE THROUGHPUT BENCHMARK (%d Transactions per Thread Tier)%n", txCount);
            System.out.println("===================================================================================================================================");
            System.out.println("| Threads | Total Txns | Success  | Failed  | Rejected | Time (ms)  | TPS        | Avg (ms) | P50 (ms) | P95 (ms) | P99 (ms) | Invariant |");
            System.out.println("|---------|------------|----------|---------|----------|------------|------------|----------|----------|----------|----------|-----------|");

            List<BenchmarkMetrics> metrics = runner.runScalingSuite(accountIds, txCount, DEFAULT_THREAD_TIERS);
            for (BenchmarkMetrics m : metrics) {
                System.out.println(m.toFormattedRow());
            }
            System.out.println("===================================================================================================================================");

            // SQL Query Optimization Verification on the generated dataset
            try (Connection conn = cm.getConnection()) {
                long t0 = System.nanoTime();
                reportingDAO.getAccountStatementUnoptimized(conn, accountIds.get(0), 50);
                long unoptUs = (System.nanoTime() - t0) / 1_000L;

                long t1 = System.nanoTime();
                reportingDAO.getAccountStatementOptimized(conn, accountIds.get(0), 50);
                long optUs = (System.nanoTime() - t1) / 1_000L;

                System.out.printf("%nSQL Statement Optimization (on %d+ rows): Unoptimized OR = %d us | Optimized UNION ALL = %d us%n",
                        txCount, unoptUs, optUs);
                System.out.println("EXPLAIN Plan (Optimized Account Statement):");
                for (String line : reportingDAO.explainQuery(conn,
                        ReportingDAOImpl.SQL_ACCOUNT_STATEMENT_OPTIMIZED,
                        accountIds.get(0), 50, accountIds.get(0), 50, 50)) {
                    System.out.println("  " + line);
                }
            }
        } finally {
            cm.close();
        }
    }

    public static List<String> initializeSchemaAndAccounts(
            DatabaseConnectionManager cm, CustomerDAO customerDAO, AccountDAO accountDAO, int numAccounts) throws SQLException {
        List<String> accountIds = new ArrayList<>(numAccounts);
        try (Connection conn = cm.getConnection();
             Statement stmt = conn.createStatement()) {

            stmt.execute("""
                CREATE TABLE customer (
                    customer_id VARCHAR(36) PRIMARY KEY,
                    full_name VARCHAR(100) NOT NULL,
                    email VARCHAR(100) NOT NULL UNIQUE,
                    phone_number VARCHAR(20) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);
            stmt.execute("""
                CREATE TABLE account (
                    account_id VARCHAR(36) PRIMARY KEY,
                    customer_id VARCHAR(36) NOT NULL,
                    balance DECIMAL(15,2) NOT NULL DEFAULT 0.00,
                    currency VARCHAR(3) DEFAULT 'INR',
                    status VARCHAR(20) DEFAULT 'ACTIVE',
                    version BIGINT DEFAULT 0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    CONSTRAINT chk_bal CHECK (balance >= 0.00)
                );
            """);
            stmt.execute("""
                CREATE TABLE transaction (
                    transaction_id VARCHAR(64) PRIMARY KEY,
                    source_account_id VARCHAR(36),
                    destination_account_id VARCHAR(36),
                    transaction_type VARCHAR(20) NOT NULL,
                    amount DECIMAL(15,2) NOT NULL,
                    status VARCHAR(20) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);
            stmt.execute("""
                CREATE TABLE transaction_audit (
                    audit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    transaction_id VARCHAR(64) NOT NULL,
                    source_balance_before DECIMAL(15,2),
                    source_balance_after DECIMAL(15,2),
                    destination_balance_before DECIMAL(15,2),
                    destination_balance_after DECIMAL(15,2),
                    execution_thread VARCHAR(64) NOT NULL,
                    duration_ms BIGINT NOT NULL,
                    audited_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);
            stmt.execute("""
                CREATE TABLE failed_transaction (
                    failure_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    transaction_id VARCHAR(64) NOT NULL,
                    error_category VARCHAR(50) NOT NULL,
                    failure_reason TEXT NOT NULL,
                    failed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // Create all optimized indexes from schema.sql
            stmt.execute("CREATE INDEX idx_account_customer ON account(customer_id);");
            stmt.execute("CREATE INDEX idx_account_status_balance ON account(status, balance);");
            stmt.execute("CREATE INDEX idx_txn_source_created ON transaction(source_account_id, created_at DESC);");
            stmt.execute("CREATE INDEX idx_txn_dest_created ON transaction(destination_account_id, created_at DESC);");
            stmt.execute("CREATE INDEX idx_txn_status_created ON transaction(status, created_at DESC);");
            stmt.execute("CREATE INDEX idx_txn_type_created ON transaction(transaction_type, created_at DESC);");
            stmt.execute("CREATE INDEX idx_audit_txid ON transaction_audit(transaction_id);");
            stmt.execute("CREATE INDEX idx_audit_thread_time ON transaction_audit(execution_thread, audited_at DESC);");
            stmt.execute("CREATE INDEX idx_failed_txn_txid ON failed_transaction(transaction_id);");
            stmt.execute("CREATE INDEX idx_failed_txn_category ON failed_transaction(error_category, failed_at DESC);");

            customerDAO.save(conn, new Customer("CUST-BENCH", "Benchmark Pool Owner", "bench-pool@bank.com", "9999999999", LocalDateTime.now()));
            for (int i = 1; i <= numAccounts; i++) {
                String accId = String.format("ACC-B-%03d", i);
                accountDAO.save(conn, new Account(accId, "CUST-BENCH", new BigDecimal("1000000.00"), "INR",
                        AccountStatus.ACTIVE, 0, LocalDateTime.now(), LocalDateTime.now()));
                accountIds.add(accId);
            }
        }
        return accountIds;
    }
}
