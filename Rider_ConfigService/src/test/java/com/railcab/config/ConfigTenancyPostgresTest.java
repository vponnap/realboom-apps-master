package com.railcab.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.railcab.config.security.AuthPrincipal;
import com.railcab.config.setting.ChangeModels.Actor;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.RecordingEventPublisher;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * The organization columns, partial unique indexes and tenant queries on a real PostgreSQL (the other tenancy tests
 * run on H2): per-organization rows may share a key and scope, but one organization (and the shared set) holds one.
 */
@SpringBootTest(classes = ConfigServiceApplication.class, properties = {
        "spring.profiles.active=dev,test",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "railcab.config.persistence.type=postgres",
        "railcab.config.seed-defaults-on-startup=false",
        "management.tracing.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "management.opentelemetry.tracing.export.otlp.enabled=false"
})
@Import(ConfigTenancyPostgresTest.Doubles.class)
class ConfigTenancyPostgresTest {
    private static EmbeddedPostgres postgres;

    @TestConfiguration
    static class Doubles {
        @Bean
        @Primary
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

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin-1", tenantId, false), null, List.of()));
    }

    @Test
    void organizationsAndTheSharedSetEachHoldOneRowPerKeyAndScope() {
        jdbc.update("delete from config_value");
        Actor admin = new Actor("admin-1", "tok");
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "3", "shared", null, admin);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "4", "org a", null, admin);
        callerIs("org-b");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "6", "org b", null, admin);

        assertThat(jdbc.queryForObject("select count(*) from config_value where setting_key = 't.lowInt'", Integer.class))
                .isEqualTo(3);
        callerIs("org-a");
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("4");
        callerIs("org-c");
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("3");

        assertThatThrownBy(() -> jdbc.update("insert into config_value (setting_key, scope_type, scope_id, tenant_id, status, version) "
                + "values ('t.lowInt', 'GLOBAL', '', 'org-a', 'ACTIVE', 1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("insert into config_value (setting_key, scope_type, scope_id, status, version) "
                + "values ('t.lowInt', 'GLOBAL', '', 'ACTIVE', 1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
