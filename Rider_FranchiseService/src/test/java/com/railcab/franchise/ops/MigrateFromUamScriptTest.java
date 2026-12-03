package com.railcab.franchise.ops;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.PGConnection;
import org.springframework.jdbc.core.JdbcTemplate;

import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * Runs {@code ops/migrate-from-uam.sql} for real: the export part against a database shaped like Rider_UAM's franchise tables,
 * the import part against the service's own schema. psql's {@code \copy} lines are carried out with PostgreSQL's COPY through
 * the JDBC driver, everything else is executed as written.
 */
class MigrateFromUamScriptTest {
    private static final Pattern EXPORT_COPY = Pattern.compile("^\\\\copy \\((.*)\\) to '([^']+)' with \\((.*)\\)$");
    private static final Pattern IMPORT_COPY = Pattern.compile("^\\\\copy (\\w+) from '([^']+)' with \\((.*)\\)$");

    private PostgresTestDatabase target;
    private DataSource uamSource;
    private JdbcTemplate uam;
    private Path csv;

    @BeforeEach
    void setUp() throws Exception {
        target = PostgresTestDatabase.fresh();
        uamSource = PostgresTestDatabase.createDatabase("uam_copy_test");
        uam = new JdbcTemplate(uamSource);
        csv = Files.createTempDirectory("franchise-copy");
        for (String ddl : List.of(
                "create table org_unit (id varchar(64) primary key, tenant_id varchar(64), code varchar(50), name varchar(100), unit_type varchar(30), status varchar(20), owner_user_id varchar(64), version bigint default 0, created_at timestamp(6), updated_at timestamp(6))",
                "create table org_franchise_application (id varchar(64) primary key, tenant_id varchar(64), unit_id varchar(64), application_code varchar(100), agent_limit integer, fee numeric(14,2), currency varchar(3), version bigint default 0, created_at timestamp(6))",
                "create table org_employee (id varchar(64) primary key, tenant_id varchar(64), full_name varchar(200), email varchar(200), phone varchar(50), user_id varchar(64))",
                "create table org_assignment (id varchar(64) primary key, employee_id varchar(64), unit_id varchar(64), end_date date)",
                "create table org_franchise_agent (employee_id varchar(64) primary key, tenant_id varchar(64), unit_id varchar(64), application_code varchar(100), created_at timestamp(6), role_code varchar(100))",
                "create table org_franchise_plan (id varchar(64) primary key, tenant_id varchar(64), application_code varchar(100), country_code varchar(2), country_name varchar(100), state_code varchar(10), state_name varchar(100), city varchar(100), agent_limit integer, fee numeric(14,2), currency varchar(3), version bigint default 0, created_at timestamp(6), updated_at timestamp(6), district_code varchar(20) default '')",
                "create table org_franchise_agent_role (tenant_id varchar(64), application_code varchar(100), role_code varchar(100), created_at timestamp(6))",
                "create table org_franchise_owner_role (tenant_id varchar(64), application_code varchar(100), role_code varchar(100), created_at timestamp(6))")) {
            uam.execute(ddl);
        }
        seedUam();
    }

    private void seedUam() {
        String ts = "timestamp '2026-01-02 03:04:05.123456'";
        uam.update("insert into org_unit values ('f1','org-a','RBM-00001','RBM-00001','FRANCHISE','ACTIVE','owner-1',3," + ts + "," + ts + ")");
        uam.update("insert into org_unit values ('f2','org-a','RBM-00002','RBM-00002','FRANCHISE','INACTIVE','owner-2',0," + ts + "," + ts + ")");
        uam.update("insert into org_unit values ('f3','org-b','RBM-00001','RBM-00001','FRANCHISE','ACTIVE','owner-3',0," + ts + "," + ts + ")");
        uam.update("insert into org_unit values ('d1','org-a','DEP-1','Dept','DEPARTMENT','ACTIVE','someone',0," + ts + "," + ts + ")");
        uam.update("insert into org_franchise_application values ('a1','org-a','f1','MATRIMONY',20,100000.00,'INR',1," + ts + ")");
        uam.update("insert into org_franchise_application values ('a2','org-a','f1','RIDE',30,200000.00,'INR',0," + ts + ")");
        uam.update("insert into org_franchise_application values ('a3','org-b','f3','MATRIMONY',5,1.00,'INR',0," + ts + ")");
        // e1: open placement (copied); e2: placement ended (not copied); e3: no login (not copied); e4: open placement, no email
        uam.update("insert into org_employee values ('e1','org-a','Sita, \"The\" Agent','sita@x.co','999','u1')");
        uam.update("insert into org_employee values ('e2','org-a','Gone','gone@x.co',null,'u2')");
        uam.update("insert into org_employee values ('e3','org-a','NoLogin','nl@x.co',null,null)");
        uam.update("insert into org_employee values ('e4','org-a','NoMail',null,null,'u4')");
        uam.update("insert into org_assignment values ('as1','e1','f1',null)");
        uam.update("insert into org_assignment values ('as2','e2','f1',date '2026-02-01')");
        uam.update("insert into org_assignment values ('as3','e3','f1',null)");
        uam.update("insert into org_assignment values ('as4','e4','f1',null)");
        uam.update("insert into org_franchise_agent values ('e1','org-a','f1','MATRIMONY'," + ts + ",'SALES')");
        uam.update("insert into org_franchise_agent values ('e2','org-a','f1','RIDE'," + ts + ",null)");
        uam.update("insert into org_franchise_agent values ('e3','org-a','f1','RIDE'," + ts + ",null)");
        uam.update("insert into org_franchise_agent values ('e4','org-a','f1','RIDE'," + ts + ",null)");
        uam.update("insert into org_franchise_plan values ('p1','org-a','MATRIMONY','IN','India','AP','Andhra','Vizag',20,100000.00,'INR',2," + ts + "," + ts + ",'VSP')");
        uam.update("insert into org_franchise_agent_role values ('org-a','MATRIMONY','COUNSELLOR'," + ts + ")");
        uam.update("insert into org_franchise_owner_role values ('org-a','MATRIMONY','OWNER_VIEW'," + ts + ")");
    }

    private static String section(String name) throws Exception {
        String script = Files.readString(Path.of("ops", "migrate-from-uam.sql"), StandardCharsets.UTF_8);
        int from = script.indexOf(">>> " + name);
        int to = script.indexOf("<<< " + name);
        return script.substring(script.indexOf('\n', from) + 1, to);
    }

    private void runExport() throws Exception {
        try (Connection connection = uamSource.getConnection()) {
            for (String line : section("EXPORT").split("\n")) {
                Matcher m = EXPORT_COPY.matcher(line.trim());
                if (m.matches()) {
                    try (FileWriter out = new FileWriter(csv.resolve(m.group(2)).toFile(), StandardCharsets.UTF_8)) {
                        connection.unwrap(PGConnection.class).getCopyAPI().copyOut("COPY (" + m.group(1) + ") TO STDOUT WITH (" + m.group(3) + ")", out);
                    }
                }
            }
        }
    }

    private void runImport() throws Exception {
        try (Connection connection = target.dataSource().getConnection(); Statement statement = connection.createStatement()) {
            StringBuilder sql = new StringBuilder();
            for (String raw : section("IMPORT").split("\n")) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("--")) {
                    continue;
                }
                Matcher m = IMPORT_COPY.matcher(line);
                if (m.matches()) {
                    try (FileReader in = new FileReader(csv.resolve(m.group(2)).toFile(), StandardCharsets.UTF_8)) {
                        connection.unwrap(PGConnection.class).getCopyAPI().copyIn("COPY " + m.group(1) + " FROM STDIN WITH (" + m.group(3) + ")", in);
                    }
                    continue;
                }
                sql.append(raw).append('\n');
                if (line.endsWith(";")) {
                    statement.execute(sql.toString());
                    sql.setLength(0);
                }
            }
        }
    }

    private int count(String table) {
        return target.jdbc().getJdbcTemplate().queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void theFranchisesOfEveryOrganizationAreCopiedWithTheirIdsAndOnlyOpenPlacementsBecomeMembers() throws Exception {
        runExport();
        runImport();

        var jdbc = target.jdbc().getJdbcTemplate();
        assertThat(count("franchise")).isEqualTo(3);
        assertThat(jdbc.queryForList("select id from franchise order by id", String.class)).containsExactly("f1", "f2", "f3");
        assertThat(jdbc.queryForObject("select status from franchise where id = 'f1'", String.class)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select status from franchise where id = 'f2'", String.class)).as("an unknown unit status is closed").isEqualTo("CLOSED");
        assertThat(jdbc.queryForObject("select owner_user_id from franchise where id = 'f1'", String.class)).isEqualTo("owner-1");
        assertThat(jdbc.queryForObject("select tenant_id from franchise where id = 'f3'", String.class)).isEqualTo("org-b");
        assertThat(jdbc.queryForObject("select version from franchise where id = 'f1'", Long.class)).isEqualTo(3L);
        assertThat(jdbc.queryForObject("select to_char(created_at, 'YYYY-MM-DD HH24:MI:SS.US') from franchise where id = 'f1'", String.class)).isEqualTo("2026-01-02 03:04:05.123456");
        assertThat(count("franchise_application")).isEqualTo(3);
        assertThat(jdbc.queryForObject("select agent_limit from franchise_application where id = 'a2'", Integer.class)).isEqualTo(30);
        assertThat(jdbc.queryForObject("select fee from franchise_application where id = 'a1'", java.math.BigDecimal.class)).isEqualByComparingTo("100000.00");
        assertThat(jdbc.queryForList("select id from franchise_member order by id", String.class)).containsExactly("e1", "e4");
        assertThat(jdbc.queryForMap("select user_id, application_code, role_code, name, email, phone, status, member_type from franchise_member where id = 'e1'"))
                .containsEntry("user_id", "u1").containsEntry("application_code", "MATRIMONY").containsEntry("role_code", "SALES")
                .containsEntry("name", "Sita, \"The\" Agent").containsEntry("email", "sita@x.co").containsEntry("phone", "999")
                .containsEntry("status", "ACTIVE").containsEntry("member_type", "AGENT");
        assertThat(jdbc.queryForObject("select email from franchise_member where id = 'e4'", String.class)).isEmpty();
        assertThat(jdbc.queryForObject("select district_code from franchise_plan where id = 'p1'", String.class)).isEqualTo("VSP");
        assertThat(count("franchise_plan")).isEqualTo(1);
        assertThat(jdbc.queryForMap("select p.plan_scope, l.type, l.code from franchise_plan p join location l on l.id = p.location_id where p.id = 'p1'"))
                .as("the copied plan is linked to the district place made from it").containsEntry("plan_scope", "PLACE").containsEntry("type", "DISTRICT")
                .containsEntry("code", "AP-VSP");
        assertThat(jdbc.queryForObject("select count(*) from location", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForList("select audience || ':' || role_code from franchise_agent_role order by 1", String.class))
                .containsExactly("AGENT:COUNSELLOR", "OWNER:OWNER_VIEW");
    }

    @Test
    void runningTheImportAgainChangesNothingAndNeverOverwritesWhatExists() throws Exception {
        runExport();
        runImport();
        var jdbc = target.jdbc().getJdbcTemplate();
        jdbc.update("update franchise_application set agent_limit = 99 where id = 'a1'");
        jdbc.update("insert into franchise (id, tenant_id, code, owner_user_id, status, version, created_at, updated_at) values ('new','org-a','RBM-00009','o9','ACTIVE',0,now(),now())");

        runImport();

        assertThat(count("franchise")).isEqualTo(4);
        assertThat(count("franchise_application")).isEqualTo(3);
        assertThat(count("franchise_member")).isEqualTo(2);
        assertThat(count("franchise_plan")).isEqualTo(1);
        assertThat(count("franchise_agent_role")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select agent_limit from franchise_application where id = 'a1'", Integer.class)).isEqualTo(99);
    }

    @Test
    void theExportWritesTheCountsToCompareWith() throws Exception {
        runExport();

        List<String> lines = Files.readAllLines(csv.resolve("expected_counts.csv"));
        assertThat(lines).contains("org_unit(FRANCHISE),3", "org_franchise_application,3", "open agent placements,3", "org_franchise_plan,1",
                "role links (agent + owner),2").hasSize(6);
        assertThat(new ArrayList<>(lines).get(0)).isEqualTo("source,rows");
    }
}
