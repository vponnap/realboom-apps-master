package com.railcab.reports.datasources.postgres.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PostgresIdentifiersTest {

    @Test
    void quoteDoublesEmbeddedQuotes() {
        assertThat(PostgresIdentifiers.quote("my\"col")).isEqualTo("\"my\"\"col\"");
        assertThat(PostgresIdentifiers.quote("  col  ")).isEqualTo("\"col\"");
    }

    @Test
    void referencesAreQuotedPerPart() {
        assertThat(PostgresIdentifiers.quoteReference("t.col")).isEqualTo("\"t\".\"col\"");
        assertThat(PostgresIdentifiers.qualifiedTable("public", "orders")).isEqualTo("\"public\".\"orders\"");
    }

    @Test
    void blankIdentifiersAreRejected() {
        assertThatThrownBy(() -> PostgresIdentifiers.quote(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PostgresIdentifiers.quote(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PostgresIdentifiers.quoteReference(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PostgresIdentifiers.quoteReference("")).isInstanceOf(IllegalArgumentException.class);
    }
}
