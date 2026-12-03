package com.railcab.searchsync.adapter.out.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.ConnectionSpec;
import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCursor;
import com.railcab.searchsync.domain.source.SourceCursorReader;
import com.railcab.searchsync.domain.source.SourceRecord;
import com.railcab.searchsync.support.EmbeddedDatabases;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** The JDBC reader against a real PostgreSQL (embedded, no Docker): keyset paging, resume, ranges, lookups, index check. */
class JdbcSourceReaderIT {

    private static JdbcConnections connections;
    private static JdbcSourceReaderFactory factory;
    private static final Instant BASE = Instant.parse("2026-03-01T00:00:00Z");

    @BeforeAll
    static void setUp() {
        String url = EmbeddedDatabases.postgresUrl("jdbcreader");
        JdbcTemplate jdbc = new JdbcTemplate(EmbeddedDatabases.postgresDataSource("jdbcreader"));
        jdbc.execute("CREATE TABLE people (id VARCHAR(40) PRIMARY KEY, tenant_id VARCHAR(40), name VARCHAR(100), changed TIMESTAMP, "
                + "born DATE, deleted BOOLEAN DEFAULT FALSE)");
        jdbc.execute("CREATE INDEX idx_people_changed ON people (changed, id)");
        jdbc.execute("CREATE TABLE numbered (id BIGINT PRIMARY KEY, label VARCHAR(20))");
        jdbc.execute("CREATE TABLE uuids (id UUID PRIMARY KEY, label VARCHAR(20))");
        jdbc.execute("CREATE TABLE unindexed (id VARCHAR(40) PRIMARY KEY, changed TIMESTAMP)");
        for (int i = 0; i < 25; i++) {
            // five rows share each timestamp so the (updated-at, key) tuple keyset has ties to get right
            jdbc.update("INSERT INTO people (id, tenant_id, name, changed, born, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                    String.format("p%02d", i), i % 2 == 0 ? "org-a" : "org-b", "Person " + i,
                    java.time.LocalDateTime.ofInstant(BASE.plusSeconds((i / 5) * 60L), java.time.ZoneOffset.UTC), java.time.LocalDate.parse("1990-01-01"), i == 24);
        }
        jdbc.update("INSERT INTO people (id, tenant_id, name, changed) VALUES ('pnull', 'org-a', 'Never changed', NULL)");
        for (int i = 1; i <= 7; i++) {
            jdbc.update("INSERT INTO numbered VALUES (?, ?)", 100L * i, "n" + i);
            jdbc.update("INSERT INTO uuids VALUES (?, ?)", UUID.fromString("00000000-0000-0000-0000-00000000000" + i), "u" + i);
        }
        connections = new JdbcConnections(Map.of("c", new ConnectionSpec("c", "jdbc", url, "postgres", "postgres", null, null, Map.of())));
        factory = new JdbcSourceReaderFactory(connections);
    }

    @AfterAll
    static void tearDown() {
        connections.close();
    }

    private static SourceSpec people(String where) {
        return new SourceSpec("jdbc", "c", "people", null, List.of(), where, "id", "tenant_id", "changed", IndexCheck.ENFORCE, null, null);
    }

    private static List<SourceRecord> readAll(SourceSpec spec, ReadRequest request) {
        List<SourceRecord> rows = new ArrayList<>();
        try (SourceCursorReader reader = factory.open(spec, request)) {
            SourceRecord row;
            while ((row = reader.next()) != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    @Test
    void readsEveryRowOnceInKeyOrderAcrossPagesSmallerThanTheTable() {
        List<SourceRecord> rows = readAll(people(null), ReadRequest.all(4));
        assertThat(rows).hasSize(26);
        List<Object> keys = rows.stream().map(SourceRecord::key).toList();
        assertThat(keys).doesNotHaveDuplicates().isSorted();
        assertThat(rows.get(0).values()).containsEntry("name", "Person 0");
    }

    @Test
    void resumesStrictlyAfterACursor() {
        List<SourceRecord> rest = readAll(people(null), ReadRequest.all(5).resumingAfter(new SourceCursor(null, "p09")));
        assertThat(rest.get(0).key()).isEqualTo("p10");
        assertThat(rest).hasSize(26 - 10 - 0).extracting(SourceRecord::key).doesNotContain("p09");
    }

    @Test
    void filtersByTenantWithABoundParameter() {
        List<SourceRecord> rows = readAll(people(null), new ReadRequest(null, null, false, "org-b", null, 3));
        assertThat(rows).hasSize(12).allSatisfy(r -> assertThat(r.values()).containsEntry("tenant_id", "org-b"));
    }

    @Test
    void aStaticWhereIsAppliedBeforeKeysetPaging() {
        List<SourceRecord> rows = readAll(people("deleted = false"), ReadRequest.all(7));
        assertThat(rows).extracting(SourceRecord::key).doesNotContain("p24").hasSize(25);
    }

    @Test
    void updatedAtRangeReadsOrderByUpdatedAtThenKeyWithoutLosingTiedRows() {
        Instant from = BASE.plusSeconds(60);
        Instant to = BASE.plusSeconds(180);
        List<SourceRecord> rows = readAll(people(null), new ReadRequest(from, to, true, null, null, 3));
        assertThat(rows).extracting(SourceRecord::key).containsExactly("p05", "p06", "p07", "p08", "p09", "p10", "p11", "p12", "p13", "p14");
        assertThat(rows).extracting(SourceRecord::updatedAt).isSorted();
        assertThat(rows.get(0).updatedAt()).isEqualTo(from);
        // rows without an updated-at never appear in an updated-at read
        assertThat(readAll(people(null), new ReadRequest(null, null, true, null, null, 10))).extracting(SourceRecord::key).doesNotContain("pnull");
    }

    @Test
    void anUpdatedAtReadResumesInsideAGroupOfTiedTimestamps() {
        Instant tied = BASE.plusSeconds(60);
        List<SourceRecord> rest = readAll(people(null), new ReadRequest(null, null, true, null, new SourceCursor(tied, "p07"), 2));
        assertThat(rest.get(0).key()).isEqualTo("p08");
        assertThat(rest).extracting(SourceRecord::key).doesNotContain("p05", "p06", "p07");
    }

    @Test
    void timestampsBecomeInstantsAndDatesBecomeLocalDates() {
        SourceRecord row = readAll(people(null), ReadRequest.all(1)).get(0);
        assertThat(row.updatedAt()).isEqualTo(BASE);
        assertThat(row.values().get("changed")).isEqualTo(BASE);
        assertThat(row.values().get("born")).isEqualTo(java.time.LocalDate.parse("1990-01-01"));
    }

    @Test
    void numericAndUuidKeysPageAndEncodeWithTheirType() {
        SourceSpec numbered = new SourceSpec("jdbc", "c", "numbered", null, List.of(), null, "id", null, null, null, null, null);
        List<SourceRecord> rows = readAll(numbered, ReadRequest.all(3));
        assertThat(rows).extracting(SourceRecord::key).containsExactly(100L, 200L, 300L, 400L, 500L, 600L, 700L);
        assertThat(factory.decodeKey(factory.encodeKey(300L))).isEqualTo(300L);
        UUID uuid = UUID.randomUUID();
        assertThat(factory.decodeKey(factory.encodeKey(uuid))).isEqualTo(uuid);
        assertThat(factory.decodeKey(factory.encodeKey("abc"))).isEqualTo("abc");
        SourceSpec uuids = new SourceSpec("jdbc", "c", "uuids", null, List.of(), null, "id", null, null, null, null, null);
        assertThat(readAll(uuids, ReadRequest.all(3))).hasSize(7);
        assertThat(readAll(numbered, ReadRequest.all(3).resumingAfter(new SourceCursor(null, 300L)))).extracting(SourceRecord::key)
                .containsExactly(400L, 500L, 600L, 700L);
    }

    @Test
    void existingKeysAnswersWithBoundKeysOfTheRightType() {
        assertThat(factory.existingKeys(people(null), List.of("p01", "p02", "nope", "x' OR '1'='1"))).containsExactlyInAnyOrder("p01", "p02");
        SourceSpec numbered = new SourceSpec("jdbc", "c", "numbered", null, List.of(), null, "id", null, null, null, null, null);
        assertThat(factory.existingKeys(numbered, List.of("100", "250", "700"))).containsExactlyInAnyOrder("100", "700");
        SourceSpec uuids = new SourceSpec("jdbc", "c", "uuids", null, List.of(), null, "id", null, null, null, null, null);
        assertThat(factory.existingKeys(uuids, List.of("00000000-0000-0000-0000-000000000003", "00000000-0000-0000-0000-0000000000ff")))
                .containsExactly("00000000-0000-0000-0000-000000000003");
        assertThat(factory.existingKeys(people("deleted = false"), List.of("p24", "p23"))).containsExactly("p23");
    }

    @Test
    void aCustomQueryIsReadThroughASubquery() {
        SourceSpec query = new SourceSpec("jdbc", "c", null,
                "SELECT p.id, upper(p.name) AS shout, (SELECT count(*) FROM numbered) AS counted FROM people p WHERE p.deleted = false",
                List.of(), null, "id", null, null, IndexCheck.SKIP, null, null);
        List<SourceRecord> rows = readAll(query, ReadRequest.all(10));
        assertThat(rows).hasSize(25);
        assertThat(rows.get(0).values()).containsEntry("shout", "PERSON 0").containsEntry("counted", 7L);
        assertThat(factory.existingKeys(query, List.of("p00", "p24"))).containsExactly("p00");
    }

    @Test
    void theSupportingIndexCheckPassesOrFailsWithAnActionableMessage() {
        factory.verifyUpdatedAtIndex(people(null));
        SourceSpec unindexed = new SourceSpec("jdbc", "c", "unindexed", null, List.of(), null, "id", null, "changed", IndexCheck.ENFORCE, null, null);
        assertThatThrownBy(() -> factory.verifyUpdatedAtIndex(unindexed)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no index starting with changed");
        SourceSpec query = new SourceSpec("jdbc", "c", null, "SELECT id, changed FROM unindexed", List.of(), null, "id", null, "changed",
                IndexCheck.ENFORCE, null, null);
        assertThatThrownBy(() -> factory.verifyUpdatedAtIndex(query)).isInstanceOf(InvalidJobException.class).hasMessageContaining("SKIP");
    }

    @Test
    void aMissingTableIsASourceFailureNotAnEmptyResult() {
        SourceSpec missing = new SourceSpec("jdbc", "c", "no_such_table", null, List.of(), null, "id", null, null, null, null, null);
        assertThatThrownBy(() -> readAll(missing, ReadRequest.all(5)))
                .isInstanceOf(com.railcab.searchsync.domain.error.SourceUnavailableException.class);
    }

    @Test
    void theConnectionIsReadOnly() throws Exception {
        try (var connection = connections.dataSource("c").getConnection()) {
            assertThat(connection.isReadOnly()).isTrue();
            assertThatThrownBy(() -> connection.createStatement().executeUpdate("DELETE FROM people")).isInstanceOf(java.sql.SQLException.class);
        }
        assertThat(Set.of(1)).isNotEmpty();
    }
}
