package com.enterprise.banking;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.enterprise.banking.config.DatabaseConnectionManager;
import com.enterprise.banking.dao.impl.AccountDAOImpl;
import com.enterprise.banking.dao.impl.CustomerDAOImpl;
import com.enterprise.banking.dao.impl.TransactionDAOImpl;
import com.enterprise.banking.dto.TransactionRequest;
import com.enterprise.banking.dto.TransactionResult;
import com.enterprise.banking.model.Account;
import com.enterprise.banking.model.AccountStatus;
import com.enterprise.banking.model.Customer;
import com.enterprise.banking.model.TransactionType;
import com.enterprise.banking.service.BankingTransactionEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SLF4J MDC Structured Logging Tests (PDF Section 6.4)")
class StructuredLoggingTest {

    private DatabaseConnectionManager testConnectionManager;
    private AccountDAOImpl accountDAO;
    private TransactionDAOImpl transactionDAO;
    private CustomerDAOImpl customerDAO;
    private BankingTransactionEngine engine;

    private ListAppender<ILoggingEvent> listAppender;
    private Logger engineLogger;

    @BeforeEach
    void setUp() throws SQLException {
        // Setup H2 in-memory DB
        String testDbUrl = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
        testConnectionManager = DatabaseConnectionManager.createForTest(testDbUrl, "sa", "");

        accountDAO = new AccountDAOImpl();
        transactionDAO = new TransactionDAOImpl();
        customerDAO = new CustomerDAOImpl();
        engine = new BankingTransactionEngine(accountDAO, transactionDAO, testConnectionManager);

        try (Connection conn = testConnectionManager.getConnection();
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

            customerDAO.save(conn, new Customer("CUST_LOG", "Log User", "log@bank.com", "9999999999", LocalDateTime.now()));
            accountDAO.save(conn, new Account("ACC_LOG_1", "CUST_LOG", new BigDecimal("10000.00"), "INR", AccountStatus.ACTIVE, 0, LocalDateTime.now(), LocalDateTime.now()));
        }

        // Attach ListAppender to capture SLF4J logs from BankingTransactionEngine
        engineLogger = (Logger) LoggerFactory.getLogger(BankingTransactionEngine.class);
        listAppender = new ListAppender<>();
        listAppender.start();
        engineLogger.addAppender(listAppender);
    }

    @AfterEach
    void tearDown() {
        if (engineLogger != null && listAppender != null) {
            engineLogger.detachAppender(listAppender);
            listAppender.stop();
        }
        if (testConnectionManager != null) {
            testConnectionManager.close();
        }
        MDC.clear();
    }

    @Test
    @DisplayName("STRUCTURED LOGGING: Success event records txId, account, op, result, duration, errorCategory")
    void testStructuredLoggingOnSuccess() {
        TransactionRequest req = new TransactionRequest("TXN-LOG-SUCC-1", null, "ACC_LOG_1", new BigDecimal("2500.00"), TransactionType.DEPOSIT);
        TransactionResult res = engine.process(req);
        assertTrue(res.isSuccess());

        ILoggingEvent successEvent = listAppender.list.stream()
                .filter(e -> e.getFormattedMessage().contains("committed successfully"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected success log line"));

        assertEquals(Level.INFO, successEvent.getLevel());

        Map<String, String> mdc = successEvent.getMDCPropertyMap();
        assertEquals("TXN-LOG-SUCC-1", mdc.get("txId"));
        assertEquals("ACC_LOG_1", mdc.get("account"));
        assertEquals("DEPOSIT", mdc.get("op"));
        assertEquals("SUCCESS", mdc.get("result"));
        assertEquals("NONE", mdc.get("errorCategory"));
        assertNotNull(mdc.get("duration"));
        assertNotNull(mdc.get("thread"));
    }

    @Test
    @DisplayName("STRUCTURED LOGGING: Failed event records WARN level with INSUFFICIENT_FUNDS category")
    void testStructuredLoggingOnFailure() {
        TransactionRequest req = new TransactionRequest("TXN-LOG-FAIL-1", "ACC_LOG_1", null, new BigDecimal("50000.00"), TransactionType.WITHDRAWAL);
        TransactionResult res = engine.process(req);
        assertTrue(res.isFailed());

        ILoggingEvent failEvent = listAppender.list.stream()
                .filter(e -> e.getFormattedMessage().contains("FAILED"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected failed log line"));

        assertEquals(Level.WARN, failEvent.getLevel());

        Map<String, String> mdc = failEvent.getMDCPropertyMap();
        assertEquals("TXN-LOG-FAIL-1", mdc.get("txId"));
        assertEquals("ACC_LOG_1", mdc.get("account"));
        assertEquals("WITHDRAWAL", mdc.get("op"));
        assertEquals("FAILED", mdc.get("result"));
        assertEquals("INSUFFICIENT_FUNDS", mdc.get("errorCategory"));
        assertNotNull(mdc.get("duration"));
    }

    @Test
    @DisplayName("STRUCTURED LOGGING: Duplicate transaction records WARN level and DUPLICATE_TRANSACTION")
    void testStructuredLoggingOnDuplicate() {
        TransactionRequest req1 = new TransactionRequest("TXN-LOG-DUP-1", null, "ACC_LOG_1", new BigDecimal("100.00"), TransactionType.DEPOSIT);
        engine.process(req1);

        TransactionRequest req2 = new TransactionRequest("TXN-LOG-DUP-1", null, "ACC_LOG_1", new BigDecimal("100.00"), TransactionType.DEPOSIT);
        TransactionResult res2 = engine.process(req2);
        assertTrue(res2.isRejected());

        ILoggingEvent dupEvent = listAppender.list.stream()
                .filter(e -> e.getFormattedMessage().contains("DUPLICATE DETECTED"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected duplicate log line"));

        assertEquals(Level.WARN, dupEvent.getLevel());

        Map<String, String> mdc = dupEvent.getMDCPropertyMap();
        assertEquals("TXN-LOG-DUP-1", mdc.get("txId"));
        assertEquals("REJECTED", mdc.get("result"));
        assertEquals("DUPLICATE_TRANSACTION", mdc.get("errorCategory"));
    }

    @Test
    @DisplayName("STRUCTURED LOGGING: Invalid transaction records REJECTED and INVALID_AMOUNT")
    void testStructuredLoggingOnInvalidTransaction() {
        TransactionRequest req = new TransactionRequest("TXN-LOG-INV-1", "ACC_LOG_1", null, new BigDecimal("-100.00"), TransactionType.WITHDRAWAL);
        TransactionResult res = engine.process(req);
        assertTrue(res.isRejected());

        ILoggingEvent invEvent = listAppender.list.stream()
                .filter(e -> e.getFormattedMessage().contains("REJECTED"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected rejection log line"));

        assertEquals(Level.WARN, invEvent.getLevel());

        Map<String, String> mdc = invEvent.getMDCPropertyMap();
        assertEquals("TXN-LOG-INV-1", mdc.get("txId"));
        assertEquals("REJECTED", mdc.get("result"));
        assertEquals("INVALID_AMOUNT", mdc.get("errorCategory"));
    }

    @Test
    @DisplayName("MDC CLEANUP: MDC context is cleared on the thread after process() finishes")
    void testMdcCleanupPreventsThreadLocalLeak() {
        TransactionRequest req = new TransactionRequest("TXN-LOG-CLEAN", null, "ACC_LOG_1", new BigDecimal("500.00"), TransactionType.DEPOSIT);
        engine.process(req);

        Map<String, String> context = MDC.getCopyOfContextMap();
        assertTrue(context == null || context.isEmpty(),
                "MDC context map must be empty/null after process() completes to prevent thread-local leakage");
    }

    @Test
    @DisplayName("SECURITY & CONFIDENTIALITY: Log events do not leak sensitive credentials or secrets")
    void testNoSensitiveDataInLogs() {
        TransactionRequest req = new TransactionRequest("TXN-LOG-SEC", null, "ACC_LOG_1", new BigDecimal("100.00"), TransactionType.DEPOSIT);
        engine.process(req);

        for (ILoggingEvent event : listAppender.list) {
            String message = event.getFormattedMessage().toLowerCase();
            assertFalse(message.contains("password"), "Logs must never contain passwords");
            assertFalse(message.contains("credential"), "Logs must never contain credentials");
            assertFalse(message.contains("pin"), "Logs must never contain PIN numbers");
            assertFalse(message.contains("secret"), "Logs must never contain secrets");
        }
    }
}
