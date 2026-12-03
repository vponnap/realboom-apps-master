package com.railcab.reports.datasources.mysql.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;

import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.mysql.MySqlConstants;

class MySqlConnectionFactoryTest {

    private final MySqlConnectionFactory factory = new MySqlConnectionFactory();

    private static DatabaseConfig config(String url) {
        DatabaseConfig c = new DatabaseConfig();
        c.setDatabaseUri(url);
        c.setUsername("root");
        return c;
    }

    @Test
    void urlIsRequiredAndMustBeMySql() {
        assertThatThrownBy(() -> factory.resolveUrl(null)).hasMessage(MySqlConstants.MSG_URL_REQUIRED);
        assertThatThrownBy(() -> factory.resolveUrl(config(" "))).hasMessage(MySqlConstants.MSG_URL_REQUIRED);
        assertThatThrownBy(() -> factory.resolveUrl(config("jdbc:postgresql://h/db")))
                .hasMessage(MySqlConstants.MSG_URL_INVALID);
        assertThat(factory.resolveUrl(config("  jdbc:mysql://h/db "))).isEqualTo("jdbc:mysql://h/db");
    }

    @Test
    void databaseIsOptional() {
        DatabaseConfig c = config("jdbc:mysql://h/db");
        assertThat(factory.resolveDatabase(null)).isNull();
        assertThat(factory.resolveDatabase(c)).isNull();
        c.setSource("  shop ");
        assertThat(factory.resolveDatabase(c)).isEqualTo("shop");
    }

    @Test
    void anUnreachableServerIsASqlExceptionAndAMissingPasswordDoesNotNpe() {
        DatabaseConfig c = config("jdbc:mysql://127.0.0.1:1/none");
        c.setUseEncryption(true);

        assertThatThrownBy(() -> factory.open(c)).isInstanceOf(SQLException.class);
    }

    @Test
    void aBadUrlIsRejectedBeforeAnyConnectionIsAttempted() {
        assertThatThrownBy(() -> factory.open(config("http://example.com"))).isInstanceOf(IllegalArgumentException.class);
    }
}
