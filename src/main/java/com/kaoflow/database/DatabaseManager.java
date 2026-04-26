package com.kaoflow.database;

import com.kaoflow.util.ConfigManager;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Manages the HikariCP connection pool and schema initialization.
 */
public class DatabaseManager implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(DatabaseManager.class);
    private static DatabaseManager instance;
    private HikariDataSource dataSource;

    private DatabaseManager() {}

    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
            instance.init();
        }
        return instance;
    }

    private void init() {
        ConfigManager cfg = ConfigManager.getInstance();

        String jdbcUrl = String.format(
            "jdbc:mysql://%s:%d/%s?useSSL=false&allowPublicKeyRetrieval=true" +
            "&serverTimezone=UTC&characterEncoding=UTF-8&autoReconnect=true" +
            "&connectTimeout=5000",
            cfg.getDbHost(), cfg.getDbPort(), cfg.getDbName()
        );

        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(jdbcUrl);
        hikari.setUsername(cfg.getDbUser());
        hikari.setPassword(cfg.getDbPassword());
        hikari.setMaximumPoolSize(cfg.getDbPoolSize());
        hikari.setMinimumIdle(1);
        hikari.setConnectionTimeout(8_000);
        hikari.setInitializationFailTimeout(1);
        hikari.setIdleTimeout(600_000);
        hikari.setMaxLifetime(1_800_000);
        hikari.setPoolName("kaoflow-pool");

        hikari.addDataSourceProperty("cachePrepStmts", "true");
        hikari.addDataSourceProperty("prepStmtCacheSize", "250");
        hikari.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        hikari.addDataSourceProperty("useServerPrepStmts", "true");

        try {
            dataSource = new HikariDataSource(hikari);
            log.info("HikariCP pool initialized → {}", jdbcUrl);
            runMigrations();
        } catch (Exception e) {
            log.warn("Database unavailable ({}). Running without persistence.", e.getMessage());
            dataSource = null;
        }
    }

    /**
     * Executes the schema.sql migration script if tables don't exist.
     */
    private void runMigrations() {
        try (Connection conn = getConnection()) {
            if (tablesExist(conn)) {
                log.info("Database tables already present — skipping migration");
                return;
            }
            String sql = readSchema();
            // Execute each statement split by ';'
            for (String stmt : sql.split(";")) {
                // Strip leading comment lines from the chunk, then check if anything remains
                String cleaned = Arrays.stream(stmt.split("\n"))
                        .filter(line -> !line.trim().startsWith("--"))
                        .collect(java.util.stream.Collectors.joining("\n"))
                        .trim();
                if (!cleaned.isEmpty()) {
                    try (Statement st = conn.createStatement()) {
                        st.execute(cleaned);
                    }
                }
            }
            log.info("Database schema applied successfully");
        } catch (SQLException | IOException e) {
            log.error("Migration failed: {}", e.getMessage(), e);
            throw new RuntimeException("Database migration failed", e);
        }
    }

    private boolean tablesExist(Connection conn) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        try (ResultSet rs = meta.getTables(conn.getCatalog(), null, "signals", new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    private String readSchema() throws IOException {
        try (InputStream is = Objects.requireNonNull(
                getClass().getClassLoader().getResourceAsStream("sql/schema.sql"),
                "schema.sql not found in classpath")) {
            return new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))
                .lines().collect(Collectors.joining("\n"));
        }
    }

    public Connection getConnection() throws SQLException {
        if (dataSource == null) throw new SQLException("Database not available — check config.properties");
        return dataSource.getConnection();
    }

    public HikariDataSource getDataSource() {
        return dataSource;
    }

    public boolean isConnected() {
        try (Connection conn = getConnection()) {
            return conn.isValid(3);
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            log.info("HikariCP pool closed");
        }
    }
}
