package com.railcab.reports.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.railcab.reports.ReportsApplication;


/**
 * Starts the whole application in relational mode on a real PostgreSQL (embedded binaries, no Docker): Flyway migrates the
 * schema from empty and Hibernate VALIDATES every entity against it (ddl-auto=validate), so a drift between the entities
 * and the migrations fails here.
 */
@SpringBootTest(classes = ReportsApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.profiles.active=test,jpa"})
class JpaModeContextTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        String url = EmbeddedDatabases.freshPostgresDatabase("reports_context");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void contextStartsMigratesAndValidates() {
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);
        assertThat(tables).contains("system_configuration", "reports_configuration", "template_config",
                "custom_field_config", "reports_metadata", "merchant_report_job", "merchant_report_batch",
                "notification", "audit_log_entry", "report_lock", "global_search_index", "search_config");
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
                .isGreaterThanOrEqualTo(1);
    }
}
