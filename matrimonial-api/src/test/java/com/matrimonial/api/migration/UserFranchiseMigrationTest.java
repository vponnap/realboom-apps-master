package com.matrimonial.api.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * The franchise column of a customer is added in both migration sets (MySQL V48, PostgreSQL V13), the sets keep unique,
 * gap-free version numbers, and the PostgreSQL script runs (twice) against a users table without touching existing rows.
 */
class UserFranchiseMigrationTest {
    private static final String MYSQL_SCRIPT = "db/migration/V48__user_franchise.sql";
    private static final String POSTGRESQL_SCRIPT = "db/migration-postgresql/V13__user_franchise.sql";

    @Test
    void bothSetsAddTheFranchiseColumnAndItsIndex() throws IOException {
        for (String script : List.of(MYSQL_SCRIPT, POSTGRESQL_SCRIPT)) {
            String sql = new String(new ClassPathResource(script).getInputStream().readAllBytes()).toLowerCase();
            assertThat(sql).contains("alter table users add column").contains("franchise_id").contains("idx_users_franchise");
        }
    }

    @Test
    void eachSetHasUniqueGapFreeVersions() throws IOException {
        for (String folder : List.of("db/migration", "db/migration-postgresql")) {
            List<Integer> versions = new ArrayList<>();
            for (var resource : new PathMatchingResourcePatternResolver().getResources("classpath:" + folder + "/V*.sql")) {
                String name = resource.getFilename();
                versions.add(Integer.parseInt(name.substring(1, name.indexOf("__"))));
            }
            versions.sort(Integer::compare);
            assertThat(versions).as(folder).doesNotHaveDuplicates();
            for (int i = 0; i < versions.size(); i++) {
                assertThat(versions.get(i)).as(folder + " version at position " + i).isEqualTo(i + 1);
            }
        }
    }

    @Test
    void thePostgresqlScriptKeepsExistingRowsAndIsRepeatable() throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:franchise-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE users (id varchar(255) PRIMARY KEY, email varchar(255) NOT NULL)");
            statement.execute("INSERT INTO users (id, email) VALUES ('u1', 'a@x.com')");

            ScriptUtils.executeSqlScript(connection, new ClassPathResource(POSTGRESQL_SCRIPT));
            ScriptUtils.executeSqlScript(connection, new ClassPathResource(POSTGRESQL_SCRIPT));

            try (var rows = statement.executeQuery("SELECT franchise_id FROM users WHERE id = 'u1'")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isNull();
            }
        }
    }
}
