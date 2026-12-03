package com.rider.onboardingservice.answers;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.config.DefaultOnboardingDefinitions;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The per-type answer table on a real PostgreSQL (embedded binaries, no Docker): created from the form with plain column
 * names and NOT NULL on required fields, extended by later versions, filled from earlier completed submissions, typed per
 * field, kept working on a legacy (f_) table, and never failing the caller.
 */
class SqlSubmissionAnswerStorePostgresTest {

    private static final Instant NOW = Instant.parse("2026-10-25T10:00:00Z");

    private static EmbeddedPostgres pg;
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager txManager;
    private SqlSubmissionAnswerStore store;
    private ListAppender<ILoggingEvent> logs;
    private Logger storeLogger;

    @BeforeAll
    static void startDatabase() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stopDatabase() throws Exception {
        pg.close();
    }

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(pg.getPostgresDatabase());
        txManager = new DataSourceTransactionManager(pg.getPostgresDatabase());
        jdbc.execute("drop table if exists onboarding_submissions");
        jdbc.execute("create table onboarding_submissions (id varchar(64) primary key, type_code varchar(64) not null, "
                + "schema_version integer not null, status varchar(32) not null, answers jsonb not null)");
        for (String t : List.of("demo_type", "other", "legacy", "matrimony_agent_member")) {
            jdbc.execute("drop table if exists onboarding_answers_" + t);
        }
        store = newStore(jdbc, txManager);
        storeLogger = (Logger) LoggerFactory.getLogger(SqlSubmissionAnswerStore.class);
        logs = new ListAppender<>();
        logs.start();
        storeLogger.addAppender(logs);
    }

    @AfterEach
    void detachLogs() {
        storeLogger.detachAppender(logs);
    }

    private static SqlSubmissionAnswerStore newStore(JdbcTemplate jdbc, DataSourceTransactionManager tx) {
        return new SqlSubmissionAnswerStore(jdbc, tx, new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static SchemaField field(String key, FieldType type) {
        return field(key, type, false);
    }

    private static SchemaField field(String key, FieldType type, boolean required) {
        SchemaField f = new SchemaField();
        f.setKey(key);
        f.setType(type);
        f.setRequired(required);
        return f;
    }

    private static OnboardingSchemaDefinition definition(SchemaField... fields) {
        SchemaStep step = new SchemaStep();
        step.setFields(new ArrayList<>(List.of(fields)));
        SchemaStep empty = new SchemaStep();
        empty.setFields(null);
        OnboardingSchemaDefinition d = new OnboardingSchemaDefinition();
        d.setSteps(new ArrayList<>(List.of(step, empty)));
        return d;
    }

    private List<String> columns(String table) {
        return jdbc.queryForList("select column_name from information_schema.columns where table_schema = current_schema() "
                + "and table_name = ? order by column_name", String.class, table);
    }

    private String nullable(String table, String column) {
        return jdbc.queryForObject("select is_nullable from information_schema.columns where table_schema = current_schema() "
                + "and table_name = ? and column_name = ?", String.class, table, column);
    }

    private int rows(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private List<String> warnings() {
        return logs.list.stream().filter(e -> e.getLevel() == Level.WARN).map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    void syncCreatesTheTableWithPlainColumnNamesAndAddsColumnsForNewFieldsOnly() {
        store.syncSchema("DemoType", definition(field("fullName", FieldType.TEXT), field("age", FieldType.NUMBER),
                field("noType", null), field(" ", FieldType.TEXT), field("fullName", FieldType.DATE),
                field("updatedAt", FieldType.DATE)));

        List<String> cols = columns("onboarding_answers_demo_type");
        assertEquals(List.of("age", "field_updated_at", "full_name", "no_type", "schema_version", "submission_id", "updated_at"), cols);
        assertEquals("double precision", jdbc.queryForObject("select data_type from information_schema.columns "
                + "where table_name = 'onboarding_answers_demo_type' and column_name = 'age'", String.class));
        assertEquals("fullName", jdbc.queryForObject("select col_description('onboarding_answers_demo_type'::regclass, "
                + "(select attnum from pg_attribute where attrelid = 'onboarding_answers_demo_type'::regclass and attname = 'full_name'))",
                String.class));

        // a later version adds a field; a type change keeps the old column type; a removed field keeps its column
        store.syncSchema("DemoType", definition(field("age", FieldType.TEXT), field("joined", FieldType.DATE)));
        List<String> after = columns("onboarding_answers_demo_type");
        assertTrue(after.contains("joined") && after.contains("full_name"));
        assertEquals("double precision", jdbc.queryForObject("select data_type from information_schema.columns "
                + "where table_name = 'onboarding_answers_demo_type' and column_name = 'age'", String.class));
        assertTrue(warnings().stream().anyMatch(w -> w.contains("onboarding_answers_demo_type.age")));
    }

    @Test
    void aLaterKeyThatSanitisesToAnExistingColumnGetsItsOwnColumn() {
        store.syncSchema("DemoType", definition(field("fullName", FieldType.TEXT)));
        OnboardingSchemaDefinition v2 = definition(field("full_name", FieldType.TEXT), field("fullName", FieldType.TEXT));
        store.save("s1", "DemoType", 2, Map.of("fullName", "Asha", "full_name", "Other"), v2);

        Map<String, Object> row = jdbc.queryForMap("select * from onboarding_answers_demo_type where submission_id = 's1'");
        assertEquals("Asha", row.get("full_name"));
        assertEquals("Other", row.get("full_name_2"));
    }

    @Test
    void requiredFieldsAreNotNullOptionalOnesNullable() {
        store.syncSchema("DemoType", definition(field("name", FieldType.TEXT, true), field("note", FieldType.TEXT),
                field("agree", FieldType.CHECKBOX, true)));

        assertEquals("NO", nullable("onboarding_answers_demo_type", "name"));
        assertEquals("NO", nullable("onboarding_answers_demo_type", "agree"));
        assertEquals("YES", nullable("onboarding_answers_demo_type", "note"));
    }

    @Test
    void aRequiredCheckboxLeftFalseIsStoredAsFalse() {
        OnboardingSchemaDefinition d = definition(field("name", FieldType.TEXT, true), field("agree", FieldType.CHECKBOX, true));
        store.save("s1", "DemoType", 1, Map.of("name", "Asha", "agree", false), d);

        assertEquals(false, jdbc.queryForObject("select agree from onboarding_answers_demo_type where submission_id = 's1'", Boolean.class));
    }

    @Test
    void aSubmissionMissingARequiredAnswerIsNotWrittenAndTheWarningNamesColumnsNotValues() {
        OnboardingSchemaDefinition d = definition(field("name", FieldType.TEXT, true), field("dob", FieldType.DATE, true),
                field("city", FieldType.TEXT));

        store.save("s1", "DemoType", 1, Map.of("city", "Chennai", "dob", "not a date"), d);

        assertEquals(0, rows("onboarding_answers_demo_type"));
        List<String> warnings = warnings();
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("onboarding_answers_demo_type") && warnings.get(0).contains("[name, dob]"));
        assertFalse(warnings.get(0).contains("Chennai") || warnings.get(0).contains("not a date"));
    }

    @Test
    void aRequiredColumnAddedToATableWithRowsIsNullable() {
        store.save("s1", "DemoType", 1, Map.of("name", "Asha"), definition(field("name", FieldType.TEXT, true)));

        OnboardingSchemaDefinition v2 = definition(field("name", FieldType.TEXT, true), field("city", FieldType.TEXT, true));
        store.syncSchema("DemoType", v2);

        assertEquals("YES", nullable("onboarding_answers_demo_type", "city"));
        store.save("s2", "DemoType", 2, Map.of("name", "Ravi", "city", "Pune"), v2);
        assertEquals(2, rows("onboarding_answers_demo_type"));
    }

    @Test
    void aFieldNoLongerRequiredOrRemovedHasItsNotNullDroppedSoNewRowsStillFit() {
        store.syncSchema("DemoType", definition(field("name", FieldType.TEXT, true), field("phone", FieldType.PHONE, true)));
        assertEquals("NO", nullable("onboarding_answers_demo_type", "phone"));

        OnboardingSchemaDefinition v2 = definition(field("name", FieldType.TEXT, false));
        store.save("s1", "DemoType", 2, Map.of("name", "Asha"), v2);

        assertEquals("YES", nullable("onboarding_answers_demo_type", "phone"));
        assertEquals("YES", nullable("onboarding_answers_demo_type", "name"));
        assertEquals(1, rows("onboarding_answers_demo_type"));
    }

    @Test
    void saveStoresTypedValuesAndAResubmitReplacesTheRow() {
        OnboardingSchemaDefinition d = definition(field("name", FieldType.TEXT, true), field("age", FieldType.NUMBER),
                field("fee", FieldType.CURRENCY), field("agree", FieldType.CHECKBOX), field("dob", FieldType.DATE));
        Map<String, Object> answers = new HashMap<>();
        answers.put("name", "Asha");
        answers.put("age", "42");
        answers.put("fee", 12.5);
        answers.put("agree", "true");
        answers.put("dob", "1990-05-17T10:00:00Z");

        store.save("s1", "DemoType", 1, answers, d);

        Map<String, Object> row = jdbc.queryForMap("select * from onboarding_answers_demo_type where submission_id = 's1'");
        assertEquals("Asha", row.get("name"));
        assertEquals(42.0, ((Number) row.get("age")).doubleValue());
        assertEquals(12.5, ((Number) row.get("fee")).doubleValue());
        assertEquals(true, row.get("agree"));
        assertEquals("1990-05-17", row.get("dob").toString());
        assertEquals(java.sql.Timestamp.from(NOW), row.get("updated_at"));

        answers.put("name", "Asha K");
        answers.put("age", 43);
        answers.put("agree", Boolean.FALSE);
        answers.put("fee", "7");
        store.save("s1", "DemoType", 2, answers, d);

        assertEquals(1, rows("onboarding_answers_demo_type"));
        row = jdbc.queryForMap("select * from onboarding_answers_demo_type where submission_id = 's1'");
        assertEquals("Asha K", row.get("name"));
        assertEquals(43.0, ((Number) row.get("age")).doubleValue());
        assertEquals(false, row.get("agree"));
        assertEquals(2, row.get("schema_version"));
    }

    @Test
    void optionalValuesThatDoNotFitTheirColumnAreStoredAsNullNotFailed() {
        OnboardingSchemaDefinition d = definition(field("age", FieldType.NUMBER), field("fee", FieldType.CURRENCY),
                field("dob", FieldType.DATE), field("note", FieldType.TEXT));
        Map<String, Object> answers = new HashMap<>();
        answers.put("age", "old");
        answers.put("fee", "lots");
        answers.put("dob", "not a date");
        answers.put("note", "   ");

        store.save("s2", "DemoType", 1, answers, d);

        Map<String, Object> row = jdbc.queryForMap("select * from onboarding_answers_demo_type where submission_id = 's2'");
        assertNull(row.get("age"));
        assertNull(row.get("fee"));
        assertNull(row.get("dob"));
        assertNull(row.get("note"));
    }

    @Test
    void aNewTableIsFilledOnlyFromCompletedSubmissionsWithAllRequiredAnswers() {
        jdbc.update("insert into onboarding_submissions values ('a', 'OTHER', 1, 'APPROVED', '{\"name\":\"One\"}'::jsonb)");
        jdbc.update("insert into onboarding_submissions values ('b', 'OTHER', 2, 'UNDER_REVIEW', '{\"name\":\"Two\"}'::jsonb)");
        jdbc.update("insert into onboarding_submissions values ('c', 'DRIVER', 1, 'APPROVED', '{\"name\":\"Other type\"}'::jsonb)");
        jdbc.update("insert into onboarding_submissions values ('d', 'OTHER', 1, 'APPROVED', '[1]'::jsonb)");
        jdbc.update("insert into onboarding_submissions values ('e', 'OTHER', 1, 'REJECTED', '{\"city\":\"No name\"}'::jsonb)");
        jdbc.update("insert into onboarding_submissions values ('f', 'OTHER', 1, 'IN_PROGRESS', '{\"name\":\"Draft\"}'::jsonb)");

        store.syncSchema("OTHER", definition(field("name", FieldType.TEXT, true), field("city", FieldType.TEXT)));

        List<String> names = jdbc.queryForList("select name from onboarding_answers_other order by submission_id", String.class);
        assertEquals(List.of("One", "Two"), names);
        assertTrue(logs.list.stream().anyMatch(e -> e.getFormattedMessage().contains("Copied 2 existing submissions of OTHER")
                && e.getFormattedMessage().contains("skipped 1 without all required answers")));
    }

    @Test
    void aLegacyTableThatKeptItsRowsIsStillWrittenInItsOwnNaming() {
        jdbc.execute("create table onboarding_answers_legacy (submission_id varchar(64) primary key, schema_version integer not null, "
                + "updated_at timestamp not null default now(), f_full_name text)");
        jdbc.update("insert into onboarding_answers_legacy (submission_id, schema_version, f_full_name) values ('old', 1, 'Old')");

        OnboardingSchemaDefinition d = definition(field("fullName", FieldType.TEXT, true), field("city", FieldType.TEXT, true));
        store.save("s1", "LEGACY", 1, Map.of("fullName", "Asha", "city", "Pune"), d);

        assertEquals(List.of("f_city", "f_full_name", "schema_version", "submission_id", "updated_at"), columns("onboarding_answers_legacy"));
        assertEquals("YES", nullable("onboarding_answers_legacy", "f_city"));
        Map<String, Object> row = jdbc.queryForMap("select * from onboarding_answers_legacy where submission_id = 's1'");
        assertEquals("Asha", row.get("f_full_name"));
        assertEquals("Pune", row.get("f_city"));
        assertTrue(warnings().stream().anyMatch(w -> w.contains("onboarding_answers_legacy") && w.contains("f_<key>")));
    }

    @Test
    void aRealisticAgentSignupLandsInTheAgentMemberTable() {
        // what matrimonial-api's AgentSignupAnswers sends: account + profile, no fee/payment/consent fields, blanks left out
        Map<String, Object> answers = new LinkedHashMap<>();
        answers.put("email", "asha@example.com");
        answers.put("mobile", "+919876543210");
        answers.put("fullName", "Asha Kumari");
        answers.put("gender", "FEMALE");
        answers.put("dateOfBirth", "1995-04-12");
        answers.put("maritalStatus", "NEVER_MARRIED");
        answers.put("heightCm", 162);
        answers.put("annualIncome", 1200000L);
        answers.put("city", "Chennai");
        answers.put("diet", "VEGETARIAN");

        OnboardingSchemaDefinition definition = DefaultOnboardingDefinitions.matrimonyAgentMemberDefinition();
        store.syncSchema("MATRIMONY_AGENT_MEMBER", definition);
        store.save("rec-1", "MATRIMONY_AGENT_MEMBER", 1, answers, definition);

        Map<String, Object> row = jdbc.queryForMap("select * from onboarding_answers_matrimony_agent_member where submission_id = 'rec-1'");
        assertEquals("asha@example.com", row.get("email"));
        assertEquals("Asha Kumari", row.get("full_name"));
        assertEquals("1995-04-12", row.get("date_of_birth").toString());
        assertEquals("NEVER_MARRIED", row.get("marital_status"));
        assertEquals(162.0, ((Number) row.get("height_cm")).doubleValue());
        assertNull(row.get("fee_collected"));
        assertNull(row.get("payment_mode"));
        assertEquals("NO", nullable("onboarding_answers_matrimony_agent_member", "full_name"));
        assertEquals("YES", nullable("onboarding_answers_matrimony_agent_member", "fee_collected"));
        assertTrue(warnings().isEmpty(), () -> "unexpected warnings " + warnings());
    }

    @Test
    void writesWaitForTheCallersTransactionToCommit() {
        OnboardingSchemaDefinition d = definition(field("name", FieldType.TEXT));
        TransactionTemplate outer = new TransactionTemplate(txManager);

        outer.executeWithoutResult(status -> {
            store.save("s3", "DemoType", 1, Map.of("name", "Late"), d);
            Integer tableExists = jdbc.queryForObject("select count(*) from information_schema.tables "
                    + "where table_name = 'onboarding_answers_demo_type'", Integer.class);
            assertEquals(0, tableExists);
        });

        assertEquals("Late", jdbc.queryForObject("select name from onboarding_answers_demo_type where submission_id = 's3'", String.class));
    }

    @Test
    void aFailingInsertIsSwallowedAndLoggedWithTableAndColumnsButNoValues() {
        OnboardingSchemaDefinition d = definition(field("name", FieldType.TEXT, true));
        store.syncSchema("DemoType", d);
        // someone tightened the table by hand: the insert fails with a message that would quote the row
        jdbc.execute("alter table onboarding_answers_demo_type add constraint name_short check (length(name) < 3)");

        assertDoesNotThrow(() -> store.save("s1", "DemoType", 1, Map.of("name", "Asha Secret"), d));

        List<String> warnings = warnings();
        assertEquals(1, warnings.size());
        String warning = warnings.get(0);
        assertTrue(warning.contains("onboarding_answers_demo_type") && warning.contains("[name]") && warning.contains("23514"), warning);
        assertFalse(warning.contains("Asha"), warning);
    }

    @Test
    void aBrokenDatabaseNeverSurfacesToTheApplicant() {
        JdbcTemplate broken = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:postgresql://127.0.0.1:1/none", "u", "p"));
        SqlSubmissionAnswerStore failing = newStore(broken, new DataSourceTransactionManager(broken.getDataSource()));

        assertDoesNotThrow(() -> failing.save("s9", "DemoType", 1, Map.of(), definition(field("a", FieldType.TEXT))));
        assertDoesNotThrow(() -> failing.syncSchema("DemoType", definition(field("a", FieldType.TEXT))));
        assertTrue(warnings().stream().anyMatch(w -> w.contains("s9") && w.contains("not resolved")));
    }

    @Test
    void theUpsertStatementQuotesEveryIdentifierAndReplacesOnConflict() {
        assertEquals("insert into \"t\" (\"submission_id\", \"schema_version\", \"name\") values (?, ?, ?) "
                        + "on conflict (\"submission_id\") do update set \"schema_version\" = excluded.\"schema_version\", "
                        + "\"name\" = excluded.\"name\"",
                SqlSubmissionAnswerStore.upsertSql("t", List.of("submission_id", "schema_version", "name")));
    }

    @Test
    void theNoOpStoreDoesNothing() {
        NoOpSubmissionAnswerStore noop = new NoOpSubmissionAnswerStore();
        noop.save("s", "T", 1, Map.of(), definition());
        noop.syncSchema("T", definition());
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.tables where table_name = 'onboarding_answers_t'", Integer.class));
    }
}
