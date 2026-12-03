package com.matrimonial.api.migration;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Money stage 2 migrations: PostgreSQL V17 on a real PostgreSQL (embedded binaries, no Docker) and its MySQL twin V51 on H2 in
 * MySQL mode. Incomes become exact decimals without losing a value, rows with an income get INR next to it and rows without
 * one get nothing, and the checks keep an income and its currency together from then on.
 */
class AmountCurrencyMigrationTest {

    private static final Pattern MULTI_ALTER = Pattern.compile("(?is)^(ALTER TABLE \\S+)\\s+(.*)$");

    private static List<String> strings(Connection c, String sql) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<String> out = new ArrayList<>();
            while (rs.next()) {
                out.add(rs.getString(1));
            }
            return out;
        }
    }

    private static void exec(Connection c, String sql) throws SQLException {
        try (Statement statement = c.createStatement()) {
            statement.execute(sql);
        }
    }

    private static void migrate(DataSource ds, String target) {
        var config = Flyway.configure().dataSource(ds).locations("classpath:db/migration-postgresql");
        if (target != null) {
            config.target(target);
        }
        config.load().migrate();
    }

    @Test
    void postgresV17MakesIncomesDecimalsWithACurrencyAndKeepsThemTogether() throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            migrate(ds, "16");
            try (Connection c = ds.getConnection()) {
                insertProfiles(c);
                insertPreferences(c);
            }

            migrate(ds, null);

            try (Connection c = ds.getConnection()) {
                assertThat(strings(c, "select max(version::int)::text from flyway_schema_history where success")).containsExactly("17");
                assertThat(strings(c, "select table_name || '.' || column_name || ':' || data_type || ':' "
                        + "|| coalesce(numeric_precision::text, character_maximum_length::text) || ':' || coalesce(numeric_scale::text, '-') "
                        + "from information_schema.columns where table_schema = 'public' and column_name like '%annual_income%' "
                        + "order by table_name, column_name"))
                        .containsExactly(
                                "preferences.max_annual_income:numeric:19:4",
                                "preferences.max_annual_income_currency:character varying:3:-",
                                "preferences.min_annual_income:numeric:19:4",
                                "preferences.min_annual_income_currency:character varying:3:-",
                                "profiles.annual_income:numeric:19:4",
                                "profiles.annual_income_currency:character varying:3:-");
                assertIncomesBackfilled(c);

                assertThatThrownBy(() -> exec(c, "UPDATE profiles SET annual_income = 1 WHERE id = 'p2'"))
                        .isInstanceOf(SQLException.class).hasMessageContaining("ck_profiles_annual_income_currency");
                assertThatThrownBy(() -> exec(c, "UPDATE preferences SET max_annual_income_currency = 'INR' WHERE id = 'f2'"))
                        .isInstanceOf(SQLException.class).hasMessageContaining("ck_preferences_max_annual_income_currency");
                exec(c, "UPDATE profiles SET annual_income = 750000.50, annual_income_currency = 'AED' WHERE id = 'p2'");
                assertThat(strings(c, "select annual_income::text from profiles where id = 'p2'")).containsExactly("750000.5000");
            }
        }
    }

    @Test
    void mysqlV51MakesIncomesDecimalsWithACurrencyAndKeepsThemTogether() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:h2:mem:money-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1")) {
            // The columns as V1 and V15 of the MySQL set leave them (only what V51 touches).
            exec(c, "CREATE TABLE `profiles` (`id` varchar(255) NOT NULL PRIMARY KEY, `annual_income` bigint DEFAULT NULL)");
            exec(c, "CREATE TABLE `preferences` (`id` varchar(255) NOT NULL PRIMARY KEY, "
                    + "`min_annual_income` bigint NULL, `max_annual_income` bigint NULL)");
            insertProfiles(c);
            insertPreferences(c);

            String script = new String(new ClassPathResource("db/migration/V51__amount_currency_columns.sql").getInputStream()
                    .readAllBytes(), StandardCharsets.UTF_8);
            ScriptUtils.executeSqlScript(c, new ByteArrayResource(oneChangePerAlter(script).getBytes(StandardCharsets.UTF_8)));

            assertIncomesBackfilled(c);
            assertThatThrownBy(() -> exec(c, "UPDATE `profiles` SET `annual_income` = 1 WHERE `id` = 'p2'"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> exec(c, "UPDATE `preferences` SET `min_annual_income_currency` = 'INR' WHERE `id` = 'f2'"))
                    .isInstanceOf(SQLException.class);
            exec(c, "UPDATE `profiles` SET `annual_income` = 750000.50, `annual_income_currency` = 'AED' WHERE `id` = 'p2'");
            assertThat(strings(c, "select annual_income from profiles where id = 'p2'")).containsExactly("750000.5000");
        }
    }

    /**
     * MySQL takes several changes in one ALTER TABLE (comma separated); H2 takes one. Rewrites each multi-change ALTER of the
     * script into one ALTER per change, leaving every change itself exactly as the script wrote it.
     */
    static String oneChangePerAlter(String script) {
        StringBuilder out = new StringBuilder();
        // Comments first: they may contain a ';' themselves.
        String withoutComments = script.replaceAll("(?m)^\\s*--.*$", "");
        for (String statement : withoutComments.split(";")) {
            String sql = statement.trim();
            if (sql.isEmpty()) {
                continue;
            }
            Matcher alter = MULTI_ALTER.matcher(sql);
            if (!alter.matches()) {
                out.append(sql).append(";\n");
                continue;
            }
            for (String change : alter.group(2).split(",\\s*(?=(MODIFY|ADD)\\s)")) {
                out.append(alter.group(1)).append(' ').append(change.trim()).append(";\n");
            }
        }
        return out.toString();
    }

    private static void insertProfiles(Connection c) throws SQLException {
        boolean full = !strings(c, "select 1 from information_schema.columns where lower(table_name) = 'profiles' "
                + "and lower(column_name) = 'date_of_birth'").isEmpty();
        if (full) {
            for (String[] row : new String[][]{{"p1", "1200000"}, {"p2", "NULL"}}) {
                exec(c, "INSERT INTO profiles (id, annual_income, created_at, updated_at, date_of_birth, full_name, gender, "
                        + "marital_status, review_status, user_id, referral_code) VALUES ('" + row[0] + "', " + row[1] + ", now(), now(), "
                        + "'1995-01-01', 'Member', 1, 0, 'APPROVED', 'u-" + row[0] + "', 'R-" + row[0] + "')");
            }
        } else {
            exec(c, "INSERT INTO profiles (id, annual_income) VALUES ('p1', 1200000), ('p2', NULL)");
        }
    }

    private static void insertPreferences(Connection c) throws SQLException {
        boolean full = !strings(c, "select 1 from information_schema.columns where lower(table_name) = 'preferences' "
                + "and lower(column_name) = 'profile_id'").isEmpty();
        if (full) {
            exec(c, "INSERT INTO preferences (id, profile_id, min_age, max_age, min_annual_income, max_annual_income, created_at, updated_at) "
                    + "VALUES ('f1', 'p1', 25, 32, 500000, 900000, now(), now()), ('f2', 'p2', 25, 32, 300000, NULL, now(), now())");
        } else {
            exec(c, "INSERT INTO preferences (id, min_annual_income, max_annual_income) VALUES ('f1', 500000, 900000), ('f2', 300000, NULL)");
        }
    }

    private static void assertIncomesBackfilled(Connection c) throws SQLException {
        // CONCAT rather than ||: in MySQL mode || is a logical OR.
        assertThat(strings(c, "select concat(id, ':', coalesce(cast(annual_income as varchar(40)), '-'), ':', "
                + "coalesce(annual_income_currency, '-')) from profiles order by id"))
                .containsExactly("p1:1200000.0000:INR", "p2:-:-");
        assertThat(strings(c, "select concat(id, ':', coalesce(min_annual_income_currency, '-'), ':', "
                + "coalesce(max_annual_income_currency, '-')) from preferences order by id"))
                .containsExactly("f1:INR:INR", "f2:INR:-");
    }
}
