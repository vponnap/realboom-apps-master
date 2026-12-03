package com.railcab.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.railcab.config.catalog.ConfigDefaultsSeeder;
import com.railcab.config.lock.JdbcSchedulerLock;
import com.railcab.config.outbox.ConfigOutboxRelayService;
import com.railcab.config.setting.ChangeModels.Actor;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.RecordingEventPublisher;
import com.railcab.configtest.support.TestSupportConfiguration;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Runs the real Flyway migrations on a real PostgreSQL (embedded binaries, no Docker) and lets Hibernate VALIDATE
 * every entity against the migrated schema, then exercises the PostgreSQL-specific SQL: the version counter, the
 * seeding, a change, the lease SQL and the outbox relay.
 */
@SpringBootTest(classes = ConfigServiceApplication.class, properties = {
        "spring.profiles.active=dev,test",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "railcab.config.persistence.type=postgres",
        "railcab.config.seed-defaults-on-startup=true",
        "management.tracing.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "management.opentelemetry.tracing.export.otlp.enabled=false"
})
@Import(PostgresMigrationTest.Doubles.class)
class PostgresMigrationTest {
    private static EmbeddedPostgres postgres;

    /** Only the clock-independent doubles: the real JdbcSchedulerLock stays so its SQL is tested. */
    @org.springframework.boot.test.context.TestConfiguration
    static class Doubles {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        RecordingEventPublisher recordingEventPublisher() {
            return new RecordingEventPublisher();
        }
    }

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
    @Autowired
    private SettingChangeService changes;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private ConfigDefaultsSeeder seeder;
    @Autowired
    private ConfigOutboxRelayService relay;
    @Autowired
    private RecordingEventPublisher events;

    @Test
    void migrationsApplyAndEntitiesValidateAgainstTheSchema() {
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);
        assertThat(tables).contains("config_definition", "config_value", "config_value_history", "config_city",
                "config_outbox", "config_version_counter", "config_banner", "config_faq", "config_app_version",
                "scheduler_locks");
    }

    @Test
    void theCatalogIsSeededOnceOnPostgresAndAChangeWorksEndToEnd() {
        // startup already ran the catalog loader + seeder against the test catalog (10 keys)
        assertThat(jdbc.queryForObject("select count(*) from config_value_history where action = 'SEED'", Integer.class)).isEqualTo(10);
        assertThat(seeder.seed()).isZero();

        var outcome = changes.set("t.lowInt", ScopeType.GLOBAL, null, "42", "pg test", null, new Actor("admin-1", "tok"));
        assertThat(outcome.version()).isEqualTo(11);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("42");

        assertThat(relay.relay()).isEqualTo(11);
        assertThat(events.messages()).hasSize(11);
        assertThat(jdbc.queryForObject("select count(*) from config_outbox where published_at is null", Integer.class)).isZero();
    }

    @Test
    void theSchedulerLockSqlWorksOnPostgres() {
        JdbcSchedulerLock lock = new JdbcSchedulerLock(jdbc);
        JdbcSchedulerLock other = new JdbcSchedulerLock(jdbc);
        assertThat(lock.tryAcquire("pg-test", 60_000)).isTrue();
        assertThat(other.tryAcquire("pg-test", 60_000)).isFalse();
        lock.release("pg-test");
        assertThat(other.tryAcquire("pg-test", 60_000)).isTrue();
    }
}
