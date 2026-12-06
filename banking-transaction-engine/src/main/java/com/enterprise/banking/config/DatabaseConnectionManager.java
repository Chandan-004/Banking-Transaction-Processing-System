package com.enterprise.banking.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Singleton database connection manager using HikariCP.
 * Seamlessly resolves configuration with priority:
 * 1. OS Environment Variables & .env file (via EnvLoader)
 * 2. database.properties file
 * 3. Sensible local defaults
 */
public class DatabaseConnectionManager {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseConnectionManager.class);

    private static volatile DatabaseConnectionManager instance;
    private final HikariDataSource dataSource;

    private DatabaseConnectionManager() {
        Properties props = loadProperties();

        String jdbcUrl = EnvLoader.get("DB_URL", props.getProperty("db.url",
                "jdbc:mysql://localhost:3306/banking_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"));
        String username = EnvLoader.get("DB_USERNAME", props.getProperty("db.username", "root"));
        String password = EnvLoader.get("DB_PASSWORD", props.getProperty("db.password", "root"));

        int maxPoolSize = Integer.parseInt(EnvLoader.get("DB_POOL_MAX_SIZE",
                props.getProperty("db.pool.maximum-size", "25")));
        int minIdle = Integer.parseInt(EnvLoader.get("DB_POOL_MIN_IDLE",
                props.getProperty("db.pool.minimum-idle", "5")));
        long connTimeout = Long.parseLong(EnvLoader.get("DB_POOL_TIMEOUT",
                props.getProperty("db.pool.connection-timeout", "30000")));
        long idleTimeout = Long.parseLong(EnvLoader.get("DB_POOL_IDLE_TIMEOUT",
                props.getProperty("db.pool.idle-timeout", "600000")));
        long maxLifetime = Long.parseLong(EnvLoader.get("DB_POOL_MAX_LIFETIME",
                props.getProperty("db.pool.max-lifetime", "1800000")));

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);

        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(connTimeout);
        config.setIdleTimeout(idleTimeout);
        config.setMaxLifetime(maxLifetime);
        config.setPoolName("BankingTransactionEnginePool");

        // Prevents failure on initial instantiation if DB is starting up
        config.setInitializationFailTimeout(-1);

        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useServerPrepStmts", "true");
        config.addDataSourceProperty("rewriteBatchedStatements", "true");

        this.dataSource = new HikariDataSource(config);
        logger.info("Initialized HikariCP connection pool [url={}, poolSize={}]", jdbcUrl, maxPoolSize);
    }

    // Constructor for custom or test data sources
    public DatabaseConnectionManager(HikariDataSource dataSource) {
        this.dataSource = dataSource;
    }

    public static DatabaseConnectionManager getInstance() {
        if (instance == null) {
            synchronized (DatabaseConnectionManager.class) {
                if (instance == null) {
                    instance = new DatabaseConnectionManager();
                }
            }
        }
        return instance;
    }

    public static DatabaseConnectionManager createForTest(String jdbcUrl, String username, String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        // Size test pool >= 25 to avoid pool starvation on 20-worker concurrency tests
        config.setMaximumPoolSize(25);
        config.setMinimumIdle(5);
        config.setPoolName("BankingEngineTestPool");
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        return new DatabaseConnectionManager(new HikariDataSource(config));
    }

    public static DatabaseConnectionManager createEmbeddedInMemory() {
        String url = "jdbc:h2:mem:banking_db;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        return createForTest(url, "sa", "");
    }

    public static void setInstance(DatabaseConnectionManager customInstance) {
        synchronized (DatabaseConnectionManager.class) {
            instance = customInstance;
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public HikariDataSource getDataSource() {
        return dataSource;
    }

    public boolean isClosed() {
        return dataSource == null || dataSource.isClosed();
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            logger.info("HikariCP connection pool closed.");
        }
    }

    private Properties loadProperties() {
        Properties props = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("database.properties")) {
            if (in != null) {
                props.load(in);
            } else {
                logger.warn("database.properties not found on classpath, using defaults");
            }
        } catch (Exception e) {
            logger.error("Failed to load database.properties, falling back to defaults", e);
        }
        return props;
    }
}
