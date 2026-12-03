package com.matrimonial.api.migration;

import com.matrimonial.api.repository.jpa.FranchiseBiodataEntity;
import com.matrimonial.api.repository.jpa.FranchiseProposalEntity;
import com.matrimonial.api.repository.jpa.FranchiseProposalEventEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.boot.model.naming.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The franchise matrimony scripts (PostgreSQL set V14 and V15; the MySQL set has the same changes as V49 and V50) run on an empty
 * database and add only their own three tables. The JPA entities must match the tables column for column: with
 * {@code ddl-auto=validate} a column Hibernate derives under another name stops the application from starting.
 */
class FranchiseMatrimonyMigrationTest {
    private static final String[] POSTGRES = {"db/migration-postgresql/V14__franchise_matrimony.sql", "db/migration-postgresql/V15__franchise_matrimony_confirmation.sql"};
    private static final String[] MYSQL = {"db/migration/V49__franchise_matrimony.sql", "db/migration/V50__franchise_matrimony_confirmation.sql"};

    private Connection connection;

    private static String read(String resource) throws Exception {
        return new String(new ClassPathResource(resource).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    @BeforeEach
    void freshDatabase() throws Exception {
        connection = DriverManager.getConnection("jdbc:h2:mem:franchise-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        for (String script : POSTGRES) {
            // H2 has no timestamptz alias (PostgreSQL does); it is the only type name the scripts need translated.
            String sql = read(script).replace("timestamptz", "timestamp with time zone");
            ScriptUtils.executeSqlScript(connection, new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private int count(String table) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private Set<String> columnsOf(String table) throws SQLException {
        Set<String> names = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT LOWER(COLUMN_NAME) FROM INFORMATION_SCHEMA.COLUMNS WHERE LOWER(TABLE_NAME) = ?")) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString(1));
                }
            }
        }
        return names;
    }

    @Test
    void createsTheThreeTables() throws SQLException {
        assertThat(count("franchise_biodata")).isZero();
        assertThat(count("franchise_proposals")).isZero();
        assertThat(count("franchise_proposal_events")).isZero();
    }

    @Test
    void oneBiodataRecordPerProfile() throws SQLException {
        String insert = "INSERT INTO franchise_biodata (id, profile_id, tenant_id, franchise_id, created_at, updated_at) VALUES ('%s', 'p1', 'org-a', 'fr-1', now(), now())";
        execute(String.format(insert, "b1"));

        assertThatThrownBy(() -> execute(String.format(insert, "b2"))).isInstanceOf(SQLException.class);
    }

    @Test
    void aProposalAndItsStepsAreStored() throws SQLException {
        execute("INSERT INTO franchise_proposals (id, tenant_id, franchise_id, profile_a_id, profile_b_id, stage, created_by, created_at, updated_at) "
                + "VALUES ('pr1', 'org-a', 'fr-1', 'pa', 'pb', 'SHARED', 'agent', now(), now())");
        execute("INSERT INTO franchise_proposal_events (id, proposal_id, tenant_id, to_stage, actor_user_id, at) VALUES ('e1', 'pr1', 'org-a', 'SHARED', 'agent', now())");

        assertThat(count("franchise_proposals")).isEqualTo(1);
        assertThat(count("franchise_proposal_events")).isEqualTo(1);
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery("SELECT version, commission_status FROM franchise_proposals")) {
            rows.next();
            assertThat(rows.getLong(1)).isZero();
            assertThat(rows.getString(2)).isNull();
        }
    }

    @Test
    void aProposalNeedsItsOrganizationAndBothSides() {
        assertThatThrownBy(() -> execute("INSERT INTO franchise_proposals (id, franchise_id, profile_a_id, profile_b_id, stage, created_by, created_at, updated_at) "
                + "VALUES ('pr1', 'fr-1', 'pa', 'pb', 'SHARED', 'agent', now(), now())")).isInstanceOf(SQLException.class);
    }

    @Test
    void everyEntityFieldHasItsColumnUnderTheNameHibernateWillUse() throws SQLException {
        CamelCaseToUnderscoresNamingStrategy naming = new CamelCaseToUnderscoresNamingStrategy();
        List<String> missing = new ArrayList<>();
        for (Class<?> entity : List.of(FranchiseBiodataEntity.class, FranchiseProposalEntity.class, FranchiseProposalEventEntity.class)) {
            String table = entity.getAnnotation(Table.class).name();
            Set<String> columns = columnsOf(table);
            for (Field field : entity.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                Column column = field.getAnnotation(Column.class);
                String explicit = column != null ? column.name() : "";
                String name = explicit.isEmpty()
                        ? naming.toPhysicalColumnName(Identifier.toIdentifier(field.getName()), null).getText()
                        : explicit;
                if (!columns.contains(name.toLowerCase())) {
                    missing.add(table + "." + name + " (field " + field.getName() + ")");
                }
            }
        }
        assertThat(missing).as("entity fields with no column of that name").isEmpty();
    }

    @Test
    void theMySqlScriptsDefineTheSameTablesAndColumns() throws Exception {
        String postgres = read(POSTGRES[0]) + "\n" + read(POSTGRES[1]);
        String mysql = (read(MYSQL[0]) + "\n" + read(MYSQL[1])).replace("`", "");

        for (String table : new String[] {"franchise_biodata", "franchise_proposals", "franchise_proposal_events"}) {
            assertThat(mysql).contains("CREATE TABLE " + table);
        }
        assertThat(columns(mysql)).isEqualTo(columns(postgres));
    }

    /** The column names, in order, of every table of a script, including columns added later (the types differ by database). */
    private static List<String> columns(String script) {
        List<String> names = new ArrayList<>();
        for (String line : script.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("CREATE TABLE")) {
                names.add("table:" + trimmed.split(" ")[2]);
            } else if (trimmed.startsWith("ALTER TABLE") && trimmed.contains(" ADD COLUMN ")) {
                names.add(trimmed.split(" ADD COLUMN ")[1].split(" ")[0]);
            } else if (line.startsWith("  ") && !trimmed.startsWith("PRIMARY") && !trimmed.startsWith("CONSTRAINT") && !trimmed.startsWith("ALTER") && !trimmed.startsWith("CREATE")) {
                names.add(trimmed.split(" ")[0]);
            }
        }
        return names;
    }
}
