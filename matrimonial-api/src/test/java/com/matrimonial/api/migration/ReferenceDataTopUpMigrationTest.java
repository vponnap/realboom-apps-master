package com.matrimonial.api.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * The PostgreSQL reference-data scripts (V11 seeds a list only while it is empty, V12 tops every list up value by value) run
 * against an in-memory database in PostgreSQL mode. The case that went wrong in production: Ops had already typed one mother
 * tongue, so V11 skipped the whole list and the drop-down showed a single value.
 */
class ReferenceDataTopUpMigrationTest {
    private static final String V11 = "db/migration-postgresql/V11__profile_reference_data.sql";
    private static final String V12 = "db/migration-postgresql/V12__profile_reference_data_topup.sql";

    private Connection connection;

    @BeforeEach
    void freshDatabase() throws SQLException {
        connection = DriverManager.getConnection("jdbc:h2:mem:refdata-" + UUID.randomUUID() + ";MODE=PostgreSQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1");
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE platform_config_options (
                      id varchar(255) PRIMARY KEY, category varchar(50) NOT NULL, value varchar(100) NOT NULL,
                      active boolean NOT NULL, display_order int NOT NULL,
                      created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL)""");
        }
    }

    private void run(String script) {
        ScriptUtils.executeSqlScript(connection, new ClassPathResource(script));
    }

    private void insertOpsValue(String category, String value, boolean active, int order) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO platform_config_options (id, category, value, active, display_order, created_at, updated_at) VALUES ('"
                    + UUID.randomUUID() + "', '" + category + "', '" + value + "', " + active + ", " + order + ", now(), now())");
        }
    }

    private long count(String where) throws SQLException {
        try (Statement statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM platform_config_options WHERE " + where)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private List<String> values(String category) throws SQLException {
        List<String> out = new java.util.ArrayList<>();
        try (Statement statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT value FROM platform_config_options WHERE category = '" + category + "' ORDER BY display_order, value")) {
            while (rows.next()) out.add(rows.getString(1));
        }
        return out;
    }

    @Test
    void aListThatAlreadyHadAnOpsValueGetsTheWholeStarterListAndKeepsItsOwnValueOnce() throws SQLException {
        insertOpsValue("MOTHER_TONGUE", "Telugu", true, 1);

        run(V11);
        assertThat(values("MOTHER_TONGUE")).as("V11 leaves a non-empty list alone").containsExactly("Telugu");

        run(V12);
        List<String> mother = values("MOTHER_TONGUE");
        assertThat(mother).contains("Telugu", "Tamil", "Hindi", "Kannada", "Malayalam");
        assertThat(mother.stream().filter("Telugu"::equalsIgnoreCase).count()).as("the Ops value is not duplicated").isEqualTo(1);
        assertThat(mother.get(0)).as("the Ops value keeps its place, starter values come after").isEqualTo("Telugu");
    }

    @Test
    void anEmptyDatabaseEndsUpWithEveryListFilledAndRunningTheTopUpAgainAddsNothing() throws SQLException {
        run(V11);
        long afterV11 = count("1 = 1");
        run(V12);
        assertThat(count("1 = 1")).as("V12 adds nothing when V11 already seeded every list").isEqualTo(afterV11);

        run(V12);
        assertThat(count("1 = 1")).isEqualTo(afterV11);
        for (String category : List.of("RELIGION", "COMMUNITY", "MOTHER_TONGUE", "EDUCATION", "PROFESSION", "GOTHRAM", "NAKSHATRA",
                "COUNTRY", "STATE", "CITY")) {
            assertThat(count("category = '" + category + "'")).as(category).isGreaterThan(5);
        }
    }

    @Test
    void aValueOpsSwitchedOffIsNeitherReactivatedNorAddedAgainAndCaseDoesNotCreateADuplicate() throws SQLException {
        insertOpsValue("RELIGION", "hindu", false, 1);

        run(V11);
        run(V12);

        assertThat(count("category = 'RELIGION' AND lower(value) = 'hindu'")).isEqualTo(1);
        assertThat(count("category = 'RELIGION' AND lower(value) = 'hindu' AND active = false")).isEqualTo(1);
        assertThat(count("category = 'RELIGION' AND lower(value) = 'muslim' AND active = true")).isEqualTo(1);
    }
}
