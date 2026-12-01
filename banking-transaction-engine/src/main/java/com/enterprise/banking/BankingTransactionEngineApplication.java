package com.enterprise.banking;

import com.enterprise.banking.concurrency.ConcurrentTransactionProcessor;
import com.enterprise.banking.config.DatabaseConnectionManager;
import com.enterprise.banking.dao.impl.AccountDAOImpl;
import com.enterprise.banking.dao.impl.CustomerDAOImpl;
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
            logger.info("API Endpoints available: /api/status, /api/accounts, /api/transactions, /api/benchmark, /api/race");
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

    private static void initEngine() {
        accountDAO = new AccountDAOImpl();
        customerDAO = new CustomerDAOImpl();
        transactionDAO = new TransactionDAOImpl();
        engine = new BankingTransactionEngine(accountDAO, transactionDAO, connectionManager);
        concurrencyProcessor = new ConcurrentTransactionProcessor(engine, 10, 500);
        logger.info("Initialized BankingTransactionEngine and Bounded Concurrency Processor.");
    }

    private static void startHttpServer() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(SERVER_PORT), 0);

        httpServer.createContext("/api/status", new StatusHandler());
        httpServer.createContext("/api/accounts", new AccountsHandler());
        httpServer.createContext("/api/transactions", new TransactionsHandler());
        httpServer.createContext("/api/benchmark", new BenchmarkHandler());
        httpServer.createContext("/api/race", new RaceHandler());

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

    static class AccountsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCors(exchange);
                return;
            }

            try (Connection conn = connectionManager.getConnection()) {
                List<String> list = new ArrayList<>();
                String[] ids = {"ACC1001", "ACC1002", "ACC1003", "ACC_MANDATORY", "ACC9999"};
                for (String id : ids) {
                    Optional<Account> accOpt = accountDAO.findById(conn, id);
                    if (accOpt.isPresent()) {
                        Account a = accOpt.get();
                        Optional<Customer> cOpt = customerDAO.findById(conn, a.getCustomerId());
                        String custName = cOpt.map(Customer::getFullName).orElse("Customer");
                        list.add(String.format(Locale.US,
                                "{\"id\":\"%s\",\"customer\":\"%s\",\"balance\":%.2f,\"currency\":\"%s\",\"status\":\"%s\"}",
                                a.getAccountId(), custName, a.getBalance(), a.getCurrency(), a.getStatus().name()));
                    }
                }
                String json = "[" + String.join(",", list) + "]";
                sendJsonResponse(exchange, 200, json);
            } catch (SQLException e) {
                sendJsonResponse(exchange, 500, "{\"error\":\"" + e.getMessage() + "\"}");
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
            String tgt = params.get("destinationAccount");
            String typeStr = params.getOrDefault("type", "TRANSFER");
            BigDecimal amount = new BigDecimal(params.getOrDefault("amount", "100.00"));

            TransactionType type = TransactionType.valueOf(typeStr.toUpperCase());
            TransactionRequest request = new TransactionRequest(txId, src, tgt, amount, type);

            TransactionResult result = engine.process(request);

            String json = String.format(Locale.US,
                    "{\"transactionId\":\"%s\",\"status\":\"%s\",\"message\":\"%s\",\"durationMs\":%d,\"newSourceBalance\":%s,\"newDestBalance\":%s}",
                    result.transactionId(),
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

            long start = System.currentTimeMillis();
            List<TransactionRequest> requests = new ArrayList<>(count);
            String[] pool = {"ACC1001", "ACC1002", "ACC1003"};
            long batchId = System.nanoTime();

            for (int i = 0; i < count; i++) {
                String txId = "TXN-BENCH-" + batchId + "-" + i;
                String src = pool[i % pool.length];
                String tgt = pool[(i + 1) % pool.length];
                BigDecimal amt = BigDecimal.valueOf(10 + (i % 50));
                requests.add(new TransactionRequest(txId, src, tgt, amt, TransactionType.TRANSFER));
            }

            int success = 0;
            int failed = 0;
            try {
                List<TransactionResult> results;
                if (workers == concurrencyProcessor.getWorkerCount()) {
                    results = concurrencyProcessor.processBatch(requests);
                } else {
                    try (ConcurrentTransactionProcessor tempProcessor =
                                 new ConcurrentTransactionProcessor(engine, workers, Math.max(100, count))) {
                        results = tempProcessor.processBatch(requests);
                    }
                }
                for (TransactionResult res : results) {
                    if (res.isSuccess()) success++;
                    else failed++;
                }
            } catch (Exception e) {
                logger.error("Benchmark error", e);
            }

            long duration = System.currentTimeMillis() - start;
            double sec = Math.max(0.001, duration / 1000.0);
            int tps = (int) (count / sec);

            String json = String.format(Locale.US,
                    "{\"total\":%d,\"success\":%d,\"failed\":%d,\"durationMs\":%d,\"tps\":%d}",
                    count, success, failed, duration, tps);

            sendJsonResponse(exchange, 200, json);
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
            String tx1 = "TXN-CONC-7000";
            String tx2 = "TXN-CONC-5000";

            TransactionRequest req1 = new TransactionRequest(tx1, "ACC_MANDATORY", null, BigDecimal.valueOf(7000), TransactionType.WITHDRAWAL);
            TransactionRequest req2 = new TransactionRequest(tx2, "ACC_MANDATORY", null, BigDecimal.valueOf(5000), TransactionType.WITHDRAWAL);

            Future<TransactionResult> f1 = pool.submit(() -> engine.process(req1));
            Future<TransactionResult> f2 = pool.submit(() -> engine.process(req2));

            TransactionResult r1;
            TransactionResult r2;
            try {
                r1 = f1.get(5, TimeUnit.SECONDS);
                r2 = f2.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                sendJsonResponse(exchange, 500, "{\"error\":\"" + e.getMessage() + "\"}");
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
                    "{\"worker1Status\":\"%s\",\"worker2Status\":\"%s\",\"finalBalance\":%.2f}",
                    r1.status().name(), r2.status().name(), finalBalance);

            sendJsonResponse(exchange, 200, json);
        }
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
