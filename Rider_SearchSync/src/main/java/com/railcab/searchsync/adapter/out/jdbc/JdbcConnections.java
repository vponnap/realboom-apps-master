package com.railcab.searchsync.adapter.out.jdbc;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.ConnectionSpec;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The named JDBC connections: small read-only Hikari pools opened on first use. Credentials come from the connection
 * definition (environment or secret store), never from a job. The driver is found on the class path (PostgreSQL and MySQL
 * ship; another database adds its driver jar, see the README).
 */
public final class JdbcConnections implements AutoCloseable {

    private final Map<String, ConnectionSpec> specs;
    private final Map<String, HikariDataSource> pools = new ConcurrentHashMap<>();

    public JdbcConnections(Map<String, ConnectionSpec> specs) {
        this.specs = Map.copyOf(specs);
    }

    /** The pool of a named connection. */
    public HikariDataSource dataSource(String connection) {
        ConnectionSpec spec = specs.get(connection);
        if (spec == null) {
            throw new InvalidJobException("unknown JDBC connection '" + connection + "'");
        }
        if (spec.url() == null || spec.url().isBlank()) {
            throw new InvalidJobException("JDBC connection '" + connection + "' has no url; set its environment variable");
        }
        return pools.computeIfAbsent(connection, name -> create(spec));
    }

    /** The zone used to read zone-less timestamps of a connection. */
    public java.time.ZoneId zone(String connection) {
        ConnectionSpec spec = specs.get(connection);
        return spec == null ? java.time.ZoneOffset.UTC : spec.zone();
    }

    private static HikariDataSource create(ConnectionSpec spec) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(JdbcConstants.POOL_NAME_PREFIX + spec.name());
        config.setJdbcUrl(spec.url());
        config.setUsername(spec.username());
        config.setPassword(spec.password());
        config.setReadOnly(true);
        config.setAutoCommit(false);
        config.setMaximumPoolSize(Integer.parseInt(spec.options().getOrDefault(JdbcConstants.OPTION_POOL_SIZE, String.valueOf(JdbcConstants.DEFAULT_POOL_SIZE))));
        config.setMinimumIdle(JdbcConstants.MIN_IDLE);
        config.setConnectionTimeout(JdbcConstants.CONNECTION_TIMEOUT_MS);
        String driver = spec.options().get(JdbcConstants.OPTION_DRIVER);
        if (driver != null && !driver.isBlank()) {
            config.setDriverClassName(driver);
        }
        return new HikariDataSource(config);
    }

    @Override
    public void close() {
        pools.values().forEach(HikariDataSource::close);
        pools.clear();
    }
}
