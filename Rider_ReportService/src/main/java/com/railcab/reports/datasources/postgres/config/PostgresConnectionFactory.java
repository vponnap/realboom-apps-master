package com.railcab.reports.datasources.postgres.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.postgres.PostgresConstants;

/**
 * Opens short-lived JDBC connections to a customer's PostgreSQL report source. The source is configured per product at
 * runtime, so connections are opened on demand rather than from a fixed pool.
 */
@Component
@Lazy
public class PostgresConnectionFactory {

    /**
     * Opens a read-only connection. Fails fast when the URL is missing or is not a PostgreSQL URL.
     */
    public Connection open(DatabaseConfig config) throws SQLException {
        String url = resolveUrl(config);
        Properties props = new Properties();
        props.setProperty(PostgresConstants.PROP_USER, config.getUsername() == null ? "" : config.getUsername());
        props.setProperty(PostgresConstants.PROP_PASSWORD, config.getPassword() == null ? "" : config.getPassword());
        props.setProperty(PostgresConstants.PROP_APPLICATION_NAME, PostgresConstants.APPLICATION_NAME);
        props.setProperty(PostgresConstants.PROP_CONNECT_TIMEOUT,
                String.valueOf(PostgresConstants.CONNECT_TIMEOUT_SECONDS));
        props.setProperty(PostgresConstants.PROP_SOCKET_TIMEOUT,
                String.valueOf(PostgresConstants.SOCKET_TIMEOUT_SECONDS));
        if (Boolean.TRUE.equals(config.getUseEncryption())) {
            props.setProperty(PostgresConstants.PROP_SSL_MODE, PostgresConstants.SSL_MODE_REQUIRE);
        }
        DriverManager.setLoginTimeout(PostgresConstants.LOGIN_TIMEOUT_SECONDS);
        Connection connection = DriverManager.getConnection(url, props);
        try {
            connection.setReadOnly(true);
        } catch (SQLException ex) {
            connection.close();
            throw ex;
        }
        return connection;
    }

    /** The JDBC URL is held in {@code databaseUri}; it is validated here, not trusted. */
    public String resolveUrl(DatabaseConfig config) {
        String url = config == null ? null : config.getDatabaseUri();
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException(PostgresConstants.MSG_URL_REQUIRED);
        }
        String trimmed = url.trim();
        if (!trimmed.startsWith(PostgresConstants.JDBC_URL_PREFIX)) {
            throw new IllegalArgumentException(PostgresConstants.MSG_URL_INVALID);
        }
        return trimmed;
    }

    /** Schema to read from; defaults to {@code public} when the config's {@code source} is blank. */
    public String resolveSchema(DatabaseConfig config) {
        String schema = config == null ? null : config.getSource();
        return schema == null || schema.isBlank() ? PostgresConstants.DEFAULT_SCHEMA : schema.trim();
    }
}
