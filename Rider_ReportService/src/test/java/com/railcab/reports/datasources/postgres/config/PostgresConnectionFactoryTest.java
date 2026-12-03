package com.railcab.reports.datasources.postgres.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;

import org.junit.jupiter.api.Test;

import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.persistence.EmbeddedDatabases;

class PostgresConnectionFactoryTest {

    private final PostgresConnectionFactory factory = new PostgresConnectionFactory();

    private static DatabaseConfig config(String url) {
        DatabaseConfig c = new DatabaseConfig();
        c.setDatabaseUri(url);
        c.setUsername("postgres");
        c.setPassword("");
        return c;
    }

    @Test
    void urlIsRequiredAndMustBePostgres() {
        assertThatThrownBy(() -> factory.resolveUrl(null)).hasMessage(PostgresConstants.MSG_URL_REQUIRED);
        assertThatThrownBy(() -> factory.resolveUrl(config(" "))).hasMessage(PostgresConstants.MSG_URL_REQUIRED);
        assertThatThrownBy(() -> factory.resolveUrl(config("jdbc:mysql://h/db")))
                .hasMessage(PostgresConstants.MSG_URL_INVALID);
        assertThat(factory.resolveUrl(config("  jdbc:postgresql://h/db "))).isEqualTo("jdbc:postgresql://h/db");
    }

    @Test
    void schemaDefaultsToPublic() {
        DatabaseConfig c = config("jdbc:postgresql://h/db");
        assertThat(factory.resolveSchema(null)).isEqualTo("public");
        assertThat(factory.resolveSchema(c)).isEqualTo("public");
        c.setSource("  sales ");
        assertThat(factory.resolveSchema(c)).isEqualTo("sales");
    }

    @Test
    void opensAReadOnlyConnection() throws Exception {
        String url = EmbeddedDatabases.freshPostgresDatabase("factory_test");
        DatabaseConfig c = config(url);
        c.setUseEncryption(false);

        try (Connection connection = factory.open(c)) {
            assertThat(connection.isReadOnly()).isTrue();
            assertThat(connection.isValid(2)).isTrue();
        }
    }

    @Test
    void missingPasswordDoesNotNpeAndAnUnreachableServerIsASqlException() {
        DatabaseConfig c = new DatabaseConfig();
        c.setDatabaseUri("jdbc:postgresql://127.0.0.1:1/none");
        c.setUsername("nobody");

        assertThatThrownBy(() -> factory.open(c)).isInstanceOf(java.sql.SQLException.class);
    }
}
