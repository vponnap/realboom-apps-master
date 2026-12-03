package com.rider.onboardingservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * Runs the real Flyway scripts of Rider_OnboardingService on a real PostgreSQL (embedded binaries, no Docker): the whole chain must
 * apply from an empty database, end at the highest script version, and create this round's tenant_id objects.
 */
class PostgresMigrationTest {

    private static final String LATEST = "10";

    private static List<String> strings(DataSource ds, String sql, Object... args) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            List<String> out = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
            return out;
        }
    }

    private static void exec(DataSource ds, String sql, Object... args) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            ps.executeUpdate();
        }
    }

    private static DataSource migrated(EmbeddedPostgres pg) {
        DataSource ds = pg.getPostgresDatabase();
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        return ds;
    }

    @Test
    void migratesFromEmptyAndCreatesTheTenantObjects() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select max(version::int)::text from flyway_schema_history where success"))
                    .containsExactly(LATEST);
            assertThat(strings(ds, "select version from flyway_schema_history where success order by installed_rank desc limit 1"))
                    .containsExactly(LATEST);
            for (String table : List.of("onboarding_submissions")) {
                assertThat(strings(ds, "select column_name from information_schema.columns "
                        + "where table_schema = 'public' and table_name = ? and column_name = 'tenant_id'", table))
                        .as("tenant_id on %s", table).containsExactly("tenant_id");
            }
            assertThat(strings(ds, "select indexname from pg_indexes where schemaname = 'public'"))
                    .contains("idx_onboarding_submissions_tenant", "idx_onboarding_submissions_type_subject");
        }
    }

    @Test
    void v10AddsTheOptionalFranchiseOfASubmission() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = migrated(pg);

            assertThat(strings(ds, "select data_type || ':' || character_maximum_length || ':' || is_nullable "
                    + "from information_schema.columns where table_schema = 'public' "
                    + "and table_name = 'onboarding_submissions' and column_name = 'franchise_id'"))
                    .containsExactly("character varying:64:YES");
        }
    }

    @Test
    void v8DropsOnlyEmptyAnswerTablesAndIsANoOpForMissingOrFilledOnes() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("7").load().migrate();
            // as the earlier naming created them: driver empty, matrimony_member holding a row, customer and agent missing
            exec(ds, "create table onboarding_answers_driver (submission_id varchar(64) primary key, schema_version integer not null, "
                    + "updated_at timestamp not null default now(), f_full_name text)");
            exec(ds, "create table onboarding_answers_matrimony_member (submission_id varchar(64) primary key, "
                    + "schema_version integer not null, updated_at timestamp not null default now(), f_full_name text)");
            exec(ds, "insert into onboarding_answers_matrimony_member (submission_id, schema_version, f_full_name) values ('s1', 1, 'Asha')");

            Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();

            assertThat(strings(ds, "select table_name from information_schema.tables where table_schema = 'public' "
                    + "and table_name like 'onboarding_answers_%' order by table_name"))
                    .containsExactly("onboarding_answers_matrimony_member");
            assertThat(strings(ds, "select f_full_name from onboarding_answers_matrimony_member")).containsExactly("Asha");
            assertThat(strings(ds, "select version from flyway_schema_history where success order by installed_rank desc limit 1"))
                    .containsExactly(LATEST);
        }
    }

}
