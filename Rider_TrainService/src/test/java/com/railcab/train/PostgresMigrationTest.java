package com.railcab.train;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real Flyway migrations on a real PostgreSQL (embedded binaries, no Docker) and lets Hibernate
 * VALIDATE every entity against the migrated schema ({@code ddl-auto=validate}), the same way production
 * starts. This is the check that the hand-written SQL and the entities agree, including the jsonb columns,
 * the identity keys, timestamptz and the partial unique index.
 */
@SpringBootTest(classes = TrainServiceApplication.class, properties = {
        "spring.profiles.active=dev,test",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "railcab.train.persistence.type=postgres",
        "railcab.train.reconciliation.enabled=false",
        "railcab.train.report-jobs.enabled=false",
        "management.tracing.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "management.opentelemetry.tracing.export.otlp.enabled=false"
})
class PostgresMigrationTest {
    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        postgres = EmbeddedPostgres.builder().start();
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @AfterAll
    static void stop() throws IOException {
        if (postgres != null) {
            postgres.close();
        }
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void migrationsApplyAndEntitiesValidateAgainstTheSchema() {
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);
        assertThat(tables).contains("train_bookings", "train_cancellations", "train_class_commissions",
                "irctc_accounts", "travel_users", "scheduler_locks", "report_jobs", "report_job_results");
    }

    @Test
    void schemaIsAtTheLatestVersionAndV7AddsTheTenantObjects() {
        assertThat(jdbc.queryForObject("select max(version::int) from flyway_schema_history where success", Integer.class))
                .isEqualTo(9);
        for (String table : List.of("train_bookings", "train_cancellations", "travel_users", "irctc_accounts",
                "report_jobs", "train_class_commissions")) {
            assertThat(jdbc.queryForList("select column_name from information_schema.columns "
                    + "where table_schema = 'public' and table_name = ? and column_name = 'tenant_id'", String.class, table))
                    .as("tenant_id on %s", table).containsExactly("tenant_id");
        }
        assertThat(jdbc.queryForList("select indexname from pg_indexes where schemaname = 'public'", String.class))
                .contains("ix_train_bookings_tenant", "ix_train_cancellations_tenant", "ix_travel_users_tenant",
                        "ix_irctc_accounts_tenant", "ix_report_jobs_tenant", "uk_train_class_commissions_class_shared",
                        "uk_train_class_commissions_class_tenant");
        assertThat(jdbc.queryForList("select conname from pg_constraint where conname = 'uk_train_class_commissions_class_code'",
                String.class)).isEmpty();
    }

    @Test
    void classCommissionCodeIsUniquePerOrganizationAndAmongSharedRows() {
        // Smallest valid insert: look the NOT NULL columns up so the test follows the schema, not a copy of it.
        List<String> required = jdbc.queryForList("select column_name from information_schema.columns "
                + "where table_name = 'train_class_commissions' and is_nullable = 'NO' and column_default is null "
                + "and column_name not in ('class_code', 'tenant_id') and is_identity = 'NO'", String.class);
        assertThat(required).as("columns needing a value besides class_code/tenant_id").isNotNull();
        String cols = String.join(", ", required);
        String vals = required.stream().map(c -> defaultFor(c)).collect(java.util.stream.Collectors.joining(", "));
        String prefix = "insert into train_class_commissions (class_code, tenant_id" + (cols.isEmpty() ? "" : ", " + cols)
                + ") values (?, ?" + (vals.isEmpty() ? "" : ", " + vals) + ")";
        jdbc.update(prefix, "UT1", null);
        jdbc.update(prefix, "UT1", "org-a");
        jdbc.update(prefix, "UT1", "org-b");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(prefix, "UT1", null))
                .hasMessageContaining("uk_train_class_commissions_class_shared");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(prefix, "UT1", "org-a"))
                .hasMessageContaining("uk_train_class_commissions_class_tenant");
    }

    private String defaultFor(String column) {
        String type = jdbc.queryForObject("select data_type from information_schema.columns "
                + "where table_name = 'train_class_commissions' and column_name = ?", String.class, column);
        return switch (type) {
            case "boolean" -> "false";
            case "integer", "bigint", "smallint", "numeric", "double precision" -> "0";
            case "timestamp with time zone", "timestamp without time zone" -> "now()";
            default -> "'x'";
        };
    }

    @Test
    void theSchedulerLockSqlWorksOnPostgres() {
        com.railcab.train.lock.JdbcSchedulerLock lock = new com.railcab.train.lock.JdbcSchedulerLock(jdbc);
        com.railcab.train.lock.JdbcSchedulerLock other = new com.railcab.train.lock.JdbcSchedulerLock(jdbc);
        assertThat(lock.tryAcquire("pg-test", 60_000)).isTrue();
        assertThat(other.tryAcquire("pg-test", 60_000)).isFalse();
        lock.release("pg-test");
        assertThat(other.tryAcquire("pg-test", 60_000)).isTrue();
    }
}
