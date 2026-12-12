package com.enterprise.banking;

import com.enterprise.banking.benchmark.BenchmarkMetrics;
import com.enterprise.banking.benchmark.ThroughputBenchmarkRunner;
import com.enterprise.banking.benchmark.TransactionWorkloadGenerator;
import com.enterprise.banking.concurrency.ConcurrentTransactionProcessor;
import com.enterprise.banking.config.DatabaseConnectionManager;
import com.enterprise.banking.dao.ReportingDAO;
import com.enterprise.banking.dao.impl.AccountDAOImpl;
import com.enterprise.banking.dao.impl.CustomerDAOImpl;
import com.enterprise.banking.dao.impl.ReportingDAOImpl;
import com.enterprise.banking.dao.impl.TransactionDAOImpl;
import com.enterprise.banking.dto.TransactionRequest;
import com.enterprise.banking.dto.TransactionResult;
import com.enterprise.banking.model.Account;
import com.enterprise.banking.model.Customer;
import com.enterprise.banking.model.TransactionType;
import com.enterprise.banking.service.BankingTransactionEngine;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.*;

/**
 * Main application entry point for the Core Java Banking Transaction Processing Engine.
 * Runs with Pure Core Java 21 standard library (Zero Spring Boot dependencies).
 * Provides:
 * 1. Embedded database initialization and schema migration.
 * 2. High-performance transaction processing engine with pessimistic locking.
 * 3. Bounded ThreadPoolExecutor concurrency layer.
 * 4. Lightweight built-in HTTP REST server (com.sun.net.httpserver) on port 8080.
 */
public class BankingTransactionEngineApplication {

    private static final Logger logger = LoggerFactory.getLogger(BankingTransactionEngineApplication.class);
    private static final int SERVER_PORT = 8080;

    private static BankingTransactionEngine engine;
    private static AccountDAOImpl accountDAO;
    private static CustomerDAOImpl customerDAO;
    private static TransactionDAOImpl transactionDAO;
    private static ReportingDAOImpl reportingDAO;
    private static DatabaseConnectionManager connectionManager;
    private static ConcurrentTransactionProcessor concurrencyProcessor;
    private static HttpServer httpServer;

    public static void main(String[] args) {
        logger.info("=================================================================");
        logger.info("Starting Banking Transaction Processing Engine (Core Java 21)");
        logger.info("Architecture: Plain JDBC | HikariCP | Bounded Concurrency | No Spring Boot");
        logger.info("=================================================================");

        try {
            initDatabase();
            initEngine();
            startHttpServer();
            logger.info("Engine HTTP REST Server listening on port {}", SERVER_PORT);
            logger.info("API Endpoints available: /api/status, /api/customers, /api/accounts, /api/transactions, /api/benchmark, /api/race, /api/sql-optimization, /api/reports, /api/audit-feed");
        } catch (Exception e) {
            logger.error("Failed to start Banking Transaction Engine", e);
        }
    }

    private static void initDatabase() {
        boolean mysqlOnline = isPortListening("127.0.0.1", 3306, 250);
        if (mysqlOnline) {
            try {
                connectionManager = DatabaseConnectionManager.getInstance();
                try (Connection conn = connectionManager.getConnection()) {
                    logger.info("Successfully connected to primary MySQL database.");
                }
            } catch (Exception ex) {
                logger.warn("MySQL connection check failed. Falling back to embedded H2 database mode.");
                connectionManager = DatabaseConnectionManager.createEmbeddedInMemory();
                DatabaseConnectionManager.setInstance(connectionManager);
            }
        } else {
            logger.info("Local MySQL port 3306 not detected. Initializing embedded H2 in-memory MySQL database.");
            connectionManager = DatabaseConnectionManager.createEmbeddedInMemory();
            DatabaseConnectionManager.setInstance(connectionManager);
        }

        // Initialize schema and seed data
        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement()) {

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS customer (
                    customer_id VARCHAR(36) PRIMARY KEY,
                    full_name VARCHAR(100) NOT NULL,
                    email VARCHAR(100) NOT NULL UNIQUE,
                    phone_number VARCHAR(20) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS account (
                    account_id VARCHAR(36) PRIMARY KEY,
                    customer_id VARCHAR(36) NOT NULL,
                    balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
                    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
                    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                    version BIGINT NOT NULL DEFAULT 0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS transaction (
                    transaction_id VARCHAR(64) PRIMARY KEY,
                    source_account_id VARCHAR(36) NULL,
                    destination_account_id VARCHAR(36) NULL,
                    transaction_type VARCHAR(20) NOT NULL,
                    amount DECIMAL(15, 2) NOT NULL,
                    status VARCHAR(20) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS transaction_audit (
                    audit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    transaction_id VARCHAR(64) NOT NULL,
                    source_balance_before DECIMAL(15, 2) NULL,
                    source_balance_after DECIMAL(15, 2) NULL,
                    destination_balance_before DECIMAL(15, 2) NULL,
                    destination_balance_after DECIMAL(15, 2) NULL,
                    execution_thread VARCHAR(64) NOT NULL,
                    duration_ms BIGINT NOT NULL,
                    audited_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS failed_transaction (
                    failure_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    transaction_id VARCHAR(64) NOT NULL,
                    error_category VARCHAR(50) NOT NULL,
                    failure_reason TEXT NOT NULL,
                    failed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // Create optimized performance indexes idempotently
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_account_customer ON account(customer_id)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_account_status_balance ON account(status, balance)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_txn_source_created ON transaction(source_account_id, created_at DESC)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_txn_dest_created ON transaction(destination_account_id, created_at DESC)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_txn_status_created ON transaction(status, created_at DESC)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_txn_type_created ON transaction(transaction_type, created_at DESC)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_audit_txid ON transaction_audit(transaction_id)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_audit_thread_time ON transaction_audit(execution_thread, audited_at DESC)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_failed_txn_txid ON failed_transaction(transaction_id)");
            createIndexIfNotExists(stmt, "CREATE INDEX IF NOT EXISTS idx_failed_txn_category ON failed_transaction(error_category, failed_at DESC)");

            // Seed Customers and Accounts if empty
            var rs = stmt.executeQuery("SELECT COUNT(*) FROM account");
            if (rs.next() && rs.getInt(1) == 0) {
                stmt.execute("""
                    INSERT INTO customer (customer_id, full_name, email, phone_number) VALUES
                    ('CUST-1', 'Aarav Sharma', 'aarav.sharma@example.com', '+91-9876543210'),
                    ('CUST-2', 'Priya Verma', 'priya.verma@example.com', '+91-9876543211'),
                    ('CUST-3', 'Vikram Mehta', 'vikram.mehta@example.com', '+91-9876543212'),
                    ('CUST-4', 'Benchmark Runner', 'bench@example.com', '+91-9876543213'),
                    ('CUST-5', 'Suspended User', 'suspended@example.com', '+91-9876543214');
                """);

                stmt.execute("""
                    INSERT INTO account (account_id, customer_id, balance, currency, status, version) VALUES
                    ('ACC1001', 'CUST-1', 50000.00, 'INR', 'ACTIVE', 1),
                    ('ACC1002', 'CUST-2', 28500.00, 'INR', 'ACTIVE', 1),
                    ('ACC1003', 'CUST-3', 100000.00, 'INR', 'ACTIVE', 1),
                    ('ACC_MANDATORY', 'CUST-4', 10000.00, 'INR', 'ACTIVE', 1),
                    ('ACC9999', 'CUST-5', 15000.00, 'INR', 'SUSPENDED', 0);
                """);
                logger.info("Seeded initial customers and accounts into database.");
            }

        } catch (SQLException e) {
            logger.error("Failed to execute database schema setup", e);
        }
    }

    private static boolean isPortListening(String host, int port, int timeoutMs) {
        try (var socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void createIndexIfNotExists(Statement stmt, String sql) {
        try {
            stmt.execute(sql);
        } catch (SQLException ignored) {
            // Index already exists on MySQL engines without IF NOT EXISTS support
        }
    }

    private static void initEngine() {
        accountDAO = new AccountDAOImpl();
        customerDAO = new CustomerDAOImpl();
        transactionDAO = new TransactionDAOImpl();
        reportingDAO = new ReportingDAOImpl();
        engine = new BankingTransactionEngine(accountDAO, transactionDAO, connectionManager);
        concurrencyProcessor = new ConcurrentTransactionProcessor(engine, 10, 500);
        logger.info("Initialized BankingTransactionEngine and Bounded Concurrency Processor.");
    }

    private static void startHttpServer() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(SERVER_PORT), 0);

        httpServer.createContext("/api/status", new StatusHandler());
        httpServer.createContext("/api/customers", new CustomersHandler());
        httpServer.createContext("/api/accounts", new AccountsHandler());
        httpServer.createContext("/api/transactions", new TransactionsHandler());
        httpServer.createContext("/api/benchmark", new BenchmarkHandler());
        httpServer.createContext("/api/race", new RaceHandler());
        httpServer.createContext("/api/sql-optimization", new SqlOptimizationHandler());
        httpServer.createContext("/api/reports", new ReportsHandler());
        httpServer.createContext("/api/audit-feed", new AuditFeedHandler());

        httpServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        httpServer.start();
    }

    public static void shutdown() {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
        if (concurrencyProcessor != null) {
            concurrencyProcessor.close();
            concurrencyProcessor = null;
        }
        if (connectionManager != null) {
            connectionManager.close();
            connectionManager = null;
            DatabaseConnectionManager.setInstance(null);
        }
    }

    private static void sendJsonResponse(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");

        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void handleCors(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        exchange.sendResponseHeaders(204, -1);
    }

    static class StatusHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }
            int activeConnections = 0;
            if (connectionManager != null && connectionManager.getDataSource() != null
                    && connectionManager.getDataSource().getHikariPoolMXBean() != null) {
                activeConnections = connectionManager.getDataSource().getHikariPoolMXBean().getActiveConnections();
            }
            String json = String.format(Locale.US, """
                {
                    "status": "ONLINE",
                    "engine": "BankCore Transaction Processing Engine",
                    "runtime": "Pure Core Java 21 (No Spring Boot)",
                    "pool": "HikariCP",
                    "activeConnections": %d,
                    "isolation": "READ_COMMITTED"
                }
            """, activeConnections);
            sendJsonResponse(exchange, 200, json);
        }
    }

    static class CustomersHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            String sql = "SELECT customer_id, full_name, email, phone_number FROM customer ORDER BY customer_id";
            try (Connection conn = connectionManager.getConnection();
                 Statement stmt = conn.createStatement();
                 var rs = stmt.executeQuery(sql)) {
                List<String> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(String.format(Locale.US,
                            "{\"customerId\":\"%s\",\"fullName\":\"%s\",\"email\":\"%s\",\"phoneNumber\":\"%s\"}",
                            escapeJson(rs.getString("customer_id")),
                            escapeJson(rs.getString("full_name")),
                            escapeJson(rs.getString("email")),
                            escapeJson(rs.getString("phone_number"))));
                }
                sendJsonResponse(exchange, 200, "[" + String.join(",", list) + "]");
            } catch (SQLException e) {
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    static class AccountsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            String sql = "SELECT a.account_id, a.customer_id, COALESCE(c.full_name, 'Customer') AS full_name, " +
                    "a.balance, a.currency, a.status, a.version " +
                    "FROM account a LEFT JOIN customer c ON a.customer_id = c.customer_id ORDER BY a.account_id";
            try (Connection conn = connectionManager.getConnection();
                 Statement stmt = conn.createStatement();
                 var rs = stmt.executeQuery(sql)) {
                List<String> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(String.format(Locale.US,
                            "{\"id\":\"%s\",\"customerId\":\"%s\",\"customer\":\"%s\",\"balance\":%.2f,\"currency\":\"%s\",\"status\":\"%s\",\"version\":%d}",
                            escapeJson(rs.getString("account_id")),
                            escapeJson(rs.getString("customer_id")),
                            escapeJson(rs.getString("full_name")),
                            rs.getBigDecimal("balance"),
                            escapeJson(rs.getString("currency")),
                            escapeJson(rs.getString("status")),
                            rs.getLong("version")));
                }
                sendJsonResponse(exchange, 200, "[" + String.join(",", list) + "]");
            } catch (SQLException e) {
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    static class TransactionsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
                return;
            }

            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> params = parseJson(body);

            String txId = params.getOrDefault("transactionId", "TXN-" + System.currentTimeMillis());
            String src = params.getOrDefault("sourceAccount", "ACC1001");
            if ("null".equalsIgnoreCase(src)) src = null;
            String tgt = params.get("destinationAccount");
            if ("null".equalsIgnoreCase(tgt)) tgt = null;
            String typeStr = params.getOrDefault("type", "TRANSFER");

            BigDecimal amount;
            try {
                amount = new BigDecimal(params.getOrDefault("amount", "0"));
            } catch (NumberFormatException ex) {
                amount = BigDecimal.ZERO;
            }

            TransactionType type = TransactionType.valueOf(typeStr.toUpperCase());
            TransactionRequest request = new TransactionRequest(txId, src, tgt, amount, type);

            TransactionResult result = engine.process(request);

            String json = String.format(Locale.US,
                    "{\"transactionId\":\"%s\",\"status\":\"%s\",\"message\":\"%s\",\"durationMs\":%d,\"newSourceBalance\":%s,\"newDestBalance\":%s}",
                    escapeJson(result.transactionId()),
                    result.status().name(),
                    escapeJson(result.message()),
                    result.durationMs(),
                    result.sourceBalance() != null ? String.format(Locale.US, "%.2f", result.sourceBalance()) : "null",
                    result.destinationBalance() != null ? String.format(Locale.US, "%.2f", result.destinationBalance()) : "null");

            int code = result.isSuccess() ? 200 : (result.isRejected() ? 409 : 400);
            sendJsonResponse(exchange, code, json);
        }
    }

    static class BenchmarkHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> params = parseJson(body);

            int workers = Math.max(1, Integer.parseInt(params.getOrDefault("workers", "5")));
            int count = Math.max(1, Integer.parseInt(params.getOrDefault("count", "50")));
            String mode = params.getOrDefault("mode", "single");

            List<String> pool = List.of("ACC1001", "ACC1002", "ACC1003");
            ThroughputBenchmarkRunner runner = new ThroughputBenchmarkRunner(engine, connectionManager);

            try {
                if ("suite".equalsIgnoreCase(mode)) {
                    List<BenchmarkMetrics> suite = runner.runScalingSuite(
                            pool, count, ThroughputBenchmarkRunner.DEFAULT_THREAD_TIERS);
                    List<String> tierJsons = new ArrayList<>();
                    for (BenchmarkMetrics m : suite) {
                        tierJsons.add(String.format(Locale.US,
                                "{\"threads\":%d,\"total\":%d,\"success\":%d,\"failed\":%d,\"rejected\":%d," +
                                "\"durationMs\":%d,\"tps\":%.2f,\"avgLatencyMs\":%.3f,\"p95LatencyMs\":%.3f," +
                                "\"p99LatencyMs\":%.3f,\"invariantVerified\":%b}",
                                m.threadCount(), m.totalTransactions(), m.successCount(), m.failedCount(),
                                m.rejectedCount(), m.totalDurationMs(), m.throughputTps(),
                                m.avgLatencyMs(), m.p95LatencyMs(), m.p99LatencyMs(), m.balanceInvariantVerified()));
                    }
                    sendJsonResponse(exchange, 200, "{\"mode\":\"suite\",\"tiers\":[" + String.join(",", tierJsons) + "]}");
                    return;
                }

                TransactionWorkloadGenerator generator = new TransactionWorkloadGenerator(pool, System.nanoTime());
                List<TransactionRequest> workload = generator.generate(count, "TXN-BENCH-" + System.nanoTime());
                BenchmarkMetrics m = runner.runBenchmark(workload, pool, workers);

                String json = String.format(Locale.US,
                        "{\"mode\":\"single\",\"threads\":%d,\"total\":%d,\"success\":%d,\"failed\":%d," +
                        "\"rejected\":%d,\"durationMs\":%d,\"tps\":%.2f,\"avgLatencyMs\":%.3f," +
                        "\"p95LatencyMs\":%.3f,\"p99LatencyMs\":%.3f,\"invariantVerified\":%b}",
                        m.threadCount(), m.totalTransactions(), m.successCount(), m.failedCount(),
                        m.rejectedCount(), m.totalDurationMs(), m.throughputTps(),
                        m.avgLatencyMs(), m.p95LatencyMs(), m.p99LatencyMs(), m.balanceInvariantVerified());

                sendJsonResponse(exchange, 200, json);
            } catch (Exception e) {
                logger.error("Benchmark error", e);
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    static class SqlOptimizationHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            try (Connection conn = connectionManager.getConnection()) {
                long t0 = System.nanoTime();
                reportingDAO.getAccountStatementUnoptimized(conn, "ACC1001", 50);
                double unoptMs = (System.nanoTime() - t0) / 1_000_000.0;

                long t1 = System.nanoTime();
                reportingDAO.getAccountStatementOptimized(conn, "ACC1001", 50);
                double optMs = (System.nanoTime() - t1) / 1_000_000.0;

                List<String> plan1 = reportingDAO.explainQuery(conn,
                        ReportingDAOImpl.SQL_ACCOUNT_STATEMENT_OPTIMIZED,
                        "ACC1001", 50, "ACC1001", 50, 50);
                List<String> plan2 = reportingDAO.explainQuery(conn,
                        ReportingDAOImpl.SQL_TOP_ACCOUNTS_BY_VOLUME, 10);
                List<String> plan3 = reportingDAO.explainQuery(conn,
                        ReportingDAOImpl.SQL_CUSTOMER_TRANSACTION_HISTORY, "CUST-1", "CUST-1", 50);

                List<String> combinedExplain = new ArrayList<>();
                combinedExplain.add("--- EXPLAIN 1: Account Statement (UNION ALL + idx_txn_source_created / idx_txn_dest_created) ---");
                combinedExplain.addAll(plan1);
                combinedExplain.add("--- EXPLAIN 2: Top 10 Accounts by Volume (UNION ALL + PK Joins) ---");
                combinedExplain.addAll(plan2);
                combinedExplain.add("--- EXPLAIN 3: Customer Complete History (idx_account_customer + UNION) ---");
                combinedExplain.addAll(plan3);

                List<ReportingDAO.VolumeSummary> volumeSummary = reportingDAO.getVolumeSummary(conn);

                StringBuilder explainJson = new StringBuilder("[");
                for (int i = 0; i < combinedExplain.size(); i++) {
                    if (i > 0) explainJson.append(",");
                    explainJson.append("\"").append(escapeJson(combinedExplain.get(i))).append("\"");
                }
                explainJson.append("]");

                StringBuilder volJson = new StringBuilder("[");
                for (int i = 0; i < volumeSummary.size(); i++) {
                    ReportingDAO.VolumeSummary v = volumeSummary.get(i);
                    if (i > 0) volJson.append(",");
                    volJson.append(String.format(Locale.US,
                            "{\"type\":\"%s\",\"status\":\"%s\",\"count\":%d,\"amount\":%.2f}",
                            v.transactionType(), v.status(), v.txCount(), v.totalAmount()));
                }
                volJson.append("]");

                String json = String.format(Locale.US,
                        "{\"unoptimizedOrMs\":%.3f,\"optimizedUnionAllMs\":%.3f,\"explainPlan\":%s,\"volumeSummary\":%s}",
                        unoptMs, optMs, explainJson, volJson);

                sendJsonResponse(exchange, 200, json);
            } catch (SQLException e) {
                logger.error("SQL optimization check failed", e);
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    static class ReportsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            Map<String, String> query = parseQueryParams(exchange.getRequestURI().getRawQuery());
            long minTxns = 1;
            try {
                minTxns = Long.parseLong(query.getOrDefault("minTxns", "1"));
            } catch (NumberFormatException ignored) {}
            String customerId = query.getOrDefault("customerId", "CUST-1");

            try (Connection conn = connectionManager.getConnection()) {
                List<ReportingDAO.AccountVolumeReport> topAccounts = reportingDAO.getTopAccountsByVolume(conn, 10);
                List<ReportingDAO.FailedReasonGroup> failedByReason = reportingDAO.getFailedTransactionsGroupedByReason(conn);
                List<ReportingDAO.DailyTypeSummary> dailyByType = reportingDAO.getDailyAmountByType(conn);
                List<ReportingDAO.AccountVolumeReport> highVolumeAccounts = reportingDAO.getAccountsWithMoreThanNTxns(conn, minTxns);
                List<com.enterprise.banking.model.TransactionRecord> customerHistory = reportingDAO.getCustomerTransactionHistory(conn, customerId, 50);

                StringBuilder topJson = new StringBuilder("[");
                for (int i = 0; i < topAccounts.size(); i++) {
                    var r = topAccounts.get(i);
                    if (i > 0) topJson.append(",");
                    topJson.append(String.format(Locale.US,
                            "{\"accountId\":\"%s\",\"customerName\":\"%s\",\"txCount\":%d,\"totalVolume\":%.2f}",
                            escapeJson(r.accountId()), escapeJson(r.customerName()), r.txCount(), r.totalVolume()));
                }
                topJson.append("]");

                StringBuilder failJson = new StringBuilder("[");
                for (int i = 0; i < failedByReason.size(); i++) {
                    var f = failedByReason.get(i);
                    if (i > 0) failJson.append(",");
                    failJson.append(String.format(Locale.US,
                            "{\"errorCategory\":\"%s\",\"failureReason\":\"%s\",\"count\":%d}",
                            escapeJson(f.errorCategory()), escapeJson(f.failureReason()), f.failureCount()));
                }
                failJson.append("]");

                StringBuilder dailyJson = new StringBuilder("[");
                for (int i = 0; i < dailyByType.size(); i++) {
                    var d = dailyByType.get(i);
                    if (i > 0) dailyJson.append(",");
                    dailyJson.append(String.format(Locale.US,
                            "{\"date\":\"%s\",\"type\":\"%s\",\"status\":\"%s\",\"count\":%d,\"totalAmount\":%.2f}",
                            escapeJson(d.txDate()), escapeJson(d.transactionType()), escapeJson(d.status()), d.txCount(), d.totalAmount()));
                }
                dailyJson.append("]");

                StringBuilder highVolJson = new StringBuilder("[");
                for (int i = 0; i < highVolumeAccounts.size(); i++) {
                    var r = highVolumeAccounts.get(i);
                    if (i > 0) highVolJson.append(",");
                    highVolJson.append(String.format(Locale.US,
                            "{\"accountId\":\"%s\",\"customerName\":\"%s\",\"txCount\":%d,\"totalVolume\":%.2f}",
                            escapeJson(r.accountId()), escapeJson(r.customerName()), r.txCount(), r.totalVolume()));
                }
                highVolJson.append("]");

                StringBuilder custHistJson = new StringBuilder("[");
                for (int i = 0; i < customerHistory.size(); i++) {
                    var t = customerHistory.get(i);
                    if (i > 0) custHistJson.append(",");
                    custHistJson.append(String.format(Locale.US,
                            "{\"transactionId\":\"%s\",\"sourceAccount\":\"%s\",\"destinationAccount\":\"%s\",\"type\":\"%s\",\"amount\":%.2f,\"status\":\"%s\",\"createdAt\":\"%s\"}",
                            escapeJson(t.getTransactionId()),
                            escapeJson(t.getSourceAccountId()),
                            escapeJson(t.getDestinationAccountId()),
                            t.getTransactionType().name(),
                            t.getAmount(),
                            t.getStatus().name(),
                            t.getCreatedAt() != null ? t.getCreatedAt().toString() : ""));
                }
                custHistJson.append("]");

                String json = String.format(Locale.US,
                        "{\"topAccounts\":%s,\"failedByReason\":%s,\"dailyByType\":%s,\"highVolumeAccounts\":%s,\"customerHistory\":%s}",
                        topJson, failJson, dailyJson, highVolJson, custHistJson);
                sendJsonResponse(exchange, 200, json);
            } catch (SQLException e) {
                logger.error("Reports query failed", e);
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    static class AuditFeedHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            try (Connection conn = connectionManager.getConnection()) {
                List<ReportingDAO.AuditedTransactionView> audits = reportingDAO.getRecentAuditedTransactions(conn, 25);
                List<ReportingDAO.FailedTransactionView> recentFailures = reportingDAO.getRecentFailedTransactions(conn, 25);
                List<ReportingDAO.ThreadStats> threadStats = reportingDAO.getThreadThroughputStats(conn);

                StringBuilder auditJson = new StringBuilder("[");
                for (int i = 0; i < audits.size(); i++) {
                    var a = audits.get(i);
                    if (i > 0) auditJson.append(",");
                    auditJson.append(String.format(Locale.US,
                            "{\"transactionId\":\"%s\",\"type\":\"%s\",\"amount\":%.2f,\"thread\":\"%s\"," +
                            "\"durationMs\":%d,\"sourceBalanceAfter\":%s,\"destinationBalanceAfter\":%s}",
                            escapeJson(a.transactionId()), a.transactionType(), a.amount(),
                            escapeJson(a.executionThread()), a.durationMs(),
                            a.sourceBalanceAfter() != null ? String.format(Locale.US, "%.2f", a.sourceBalanceAfter()) : "null",
                            a.destinationBalanceAfter() != null ? String.format(Locale.US, "%.2f", a.destinationBalanceAfter()) : "null"));
                }
                auditJson.append("]");

                StringBuilder failJson = new StringBuilder("[");
                for (int i = 0; i < recentFailures.size(); i++) {
                    var f = recentFailures.get(i);
                    if (i > 0) failJson.append(",");
                    failJson.append(String.format(Locale.US,
                            "{\"failureId\":%d,\"transactionId\":\"%s\",\"errorCategory\":\"%s\",\"failureReason\":\"%s\",\"failedAt\":\"%s\"}",
                            f.failureId(), escapeJson(f.transactionId()), escapeJson(f.errorCategory()),
                            escapeJson(f.failureReason()), escapeJson(f.failedAt())));
                }
                failJson.append("]");

                StringBuilder threadJson = new StringBuilder("[");
                for (int i = 0; i < threadStats.size(); i++) {
                    var t = threadStats.get(i);
                    if (i > 0) threadJson.append(",");
                    threadJson.append(String.format(Locale.US,
                            "{\"thread\":\"%s\",\"count\":%d,\"avgMs\":%.3f,\"maxMs\":%d}",
                            escapeJson(t.executionThread()), t.processedCount(), t.avgDurationMs(), t.maxDurationMs()));
                }
                threadJson.append("]");

                sendJsonResponse(exchange, 200, String.format(Locale.US,
                        "{\"audits\":%s,\"recentFailures\":%s,\"threadStats\":%s}",
                        auditJson, failJson, threadJson));
            } catch (SQLException e) {
                logger.error("Audit feed failed", e);
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    static class RaceHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            // Reset ACC_MANDATORY to 10,000.00
            try (Connection conn = connectionManager.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("UPDATE account SET balance = 10000.00 WHERE account_id = 'ACC_MANDATORY'");
            } catch (SQLException e) {
                logger.error("Reset failed", e);
            }

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch gate = new CountDownLatch(1);
            String runTag = String.valueOf(System.nanoTime() % 1_000_000);
            String tx1 = "TXN-CONC-7000-" + runTag;
            String tx2 = "TXN-CONC-5000-" + runTag;

            TransactionRequest req1 = new TransactionRequest(tx1, "ACC_MANDATORY", null, BigDecimal.valueOf(7000), TransactionType.WITHDRAWAL);
            TransactionRequest req2 = new TransactionRequest(tx2, "ACC_MANDATORY", null, BigDecimal.valueOf(5000), TransactionType.WITHDRAWAL);

            Future<TransactionResult> f1 = pool.submit(() -> {
                ready.countDown();
                gate.await();
                return engine.process(req1);
            });
            Future<TransactionResult> f2 = pool.submit(() -> {
                ready.countDown();
                gate.await();
                return engine.process(req2);
            });

            TransactionResult r1;
            TransactionResult r2;
            try {
                ready.await(3, TimeUnit.SECONDS);
                gate.countDown();
                r1 = f1.get(5, TimeUnit.SECONDS);
                r2 = f2.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                sendJsonResponse(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
                return;
            } finally {
                pool.shutdown();
            }

            BigDecimal finalBalance = BigDecimal.ZERO;
            try (Connection conn = connectionManager.getConnection()) {
                finalBalance = accountDAO.findById(conn, "ACC_MANDATORY").map(Account::getBalance).orElse(BigDecimal.ZERO);
            } catch (SQLException e) {
                logger.error("Fetch balance failed", e);
            }

            String json = String.format(Locale.US,
                    "{\"tx1Id\":\"%s\",\"tx2Id\":\"%s\",\"worker1Status\":\"%s\",\"worker2Status\":\"%s\",\"finalBalance\":%.2f}",
                    tx1, tx2, r1.status().name(), r2.status().name(), finalBalance);

            sendJsonResponse(exchange, 200, json);
        }
    }

    private static Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return map;
        for (String pair : rawQuery.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                map.put(kv[0].trim(), java.net.URLDecoder.decode(kv[1].trim(), StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    private static Map<String, String> parseJson(String json) {
        Map<String, String> map = new HashMap<>();
        if (json == null || json.isBlank()) return map;
        String clean = json.trim().replaceAll("[{}\"]", "");
        String[] pairs = clean.split(",");
        for (String pair : pairs) {
            String[] kv = pair.split(":", 2);
            if (kv.length == 2) {
                map.put(kv[0].trim(), kv[1].trim());
            }
        }
        return map;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\"", "\\\"").replace("\n", " ").replace("\r", "");
    }
}
