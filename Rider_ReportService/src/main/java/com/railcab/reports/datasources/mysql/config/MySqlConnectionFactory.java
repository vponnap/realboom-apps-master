package com.railcab.reports.datasources.mysql.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.mysql.MySqlConstants;

/**
 * Opens short-lived JDBC connections to a customer's MySQL report source. The source is configured per product at
 * runtime, so connections are opened on demand rather than from a fixed pool.
 */
@Component
@Lazy
public class MySqlConnectionFactory {

    /**
     * Opens a read-only connection. Fails fast when the URL is missing or is not a MySQL URL.
     */
    public Connection open(DatabaseConfig config) throws SQLException {
        String url = resolveUrl(config);
        Properties props = new Properties();
        props.setProperty(MySqlConstants.PROP_USER, config.getUsername() == null ? "" : config.getUsername());
        props.setProperty(MySqlConstants.PROP_PASSWORD, config.getPassword() == null ? "" : config.getPassword());
        props.setProperty(MySqlConstants.PROP_CONNECT_TIMEOUT, String.valueOf(MySqlConstants.CONNECT_TIMEOUT_MS));
        props.setProperty(MySqlConstants.PROP_SOCKET_TIMEOUT, String.valueOf(MySqlConstants.SOCKET_TIMEOUT_MS));
        props.setProperty(MySqlConstants.PROP_USE_CURSOR_FETCH, MySqlConstants.TRUE);
        props.setProperty(MySqlConstants.PROP_ZERO_DATE, MySqlConstants.ZERO_DATE_TO_NULL);
        // A report source is read-only: no LOAD DATA LOCAL and no stacked statements.
        props.setProperty(MySqlConstants.PROP_LOCAL_INFILE, MySqlConstants.FALSE);
        props.setProperty(MySqlConstants.PROP_MULTI_QUERIES, MySqlConstants.FALSE);
        if (Boolean.TRUE.equals(config.getUseEncryption())) {
            props.setProperty(MySqlConstants.PROP_SSL_MODE, MySqlConstants.SSL_MODE_REQUIRED);
        }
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
            throw new IllegalArgumentException(MySqlConstants.MSG_URL_REQUIRED);
        }
        String trimmed = url.trim();
        if (!trimmed.startsWith(MySqlConstants.JDBC_URL_PREFIX)) {
            throw new IllegalArgumentException(MySqlConstants.MSG_URL_INVALID);
        }
        return trimmed;
    }

    /**
     * Database (schema) to read from: the config's {@code source}, or {@code null} to use the database named in the
     * JDBC URL.
     */
    public String resolveDatabase(DatabaseConfig config) {
        String database = config == null ? null : config.getSource();
        return database == null || database.isBlank() ? null : database.trim();
    }
}
