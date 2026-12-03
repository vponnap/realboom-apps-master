package com.railcab.searchsync.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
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
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The MongoDB reader against a real embedded server: keyset paging by _id, filters, ranges, lookups, index check. */
class MongoSourceReaderIT {

    private static final Instant BASE = Instant.parse("2026-03-01T00:00:00Z");
    private static MongoClient client;
    private static MongoConnections connections;
    private static MongoSourceReaderFactory factory;
    private static final List<ObjectId> OBJECT_IDS = new ArrayList<>();

    @BeforeAll
    static void setUp() {
        String uri = EmbeddedDatabases.mongoUri();
        client = MongoClients.create(uri);
        MongoDatabase db = client.getDatabase("reader");
        for (int i = 0; i < 25; i++) {
            db.getCollection("people").insertOne(new Document("_id", String.format("p%02d", i))
                    .append("tenantId", i % 2 == 0 ? "org-a" : "org-b").append("name", "Person " + i)
                    .append("deleted", i == 24)
                    .append("audit", new Document("updatedAt", Date.from(BASE.plusSeconds((i / 5) * 60L)))));
        }
        db.getCollection("people").insertOne(new Document("_id", "pnull").append("tenantId", "org-a").append("name", "Never changed"));
        db.getCollection("people").createIndex(new Document("audit.updatedAt", 1).append("_id", 1));
        for (int i = 0; i < 6; i++) {
            ObjectId id = new ObjectId();
            OBJECT_IDS.add(id);
            db.getCollection("oid").insertOne(new Document("_id", id).append("label", "o" + i));
        }
        db.getCollection("unindexed").insertOne(new Document("_id", "x").append("changedAt", Date.from(BASE)));
        db.getCollection("people_arch").insertOne(new Document("_id", "old1").append("tenantId", "org-a").append("name", "Archived"));
        connections = new MongoConnections(Map.of("m", new ConnectionSpec("m", "mongodb", uri, null, null, "reader", null, Map.of())));
        factory = new MongoSourceReaderFactory(connections);
    }

    @AfterAll
    static void tearDown() {
        connections.close();
        client.close();
    }

    private static SourceSpec people(String where) {
        return new SourceSpec("mongodb", "m", "people", null, List.of(), where, "_id", "tenantId", "audit.updatedAt", IndexCheck.ENFORCE,
                null, null);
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
    void readsEveryDocumentOnceInKeyOrderAcrossPagesSmallerThanTheCollection() {
        List<SourceRecord> rows = readAll(people(null), ReadRequest.all(4));
        assertThat(rows).hasSize(26);
        assertThat(rows.stream().map(SourceRecord::key).toList()).doesNotHaveDuplicates().isSorted();
    }

    @Test
    void resumesStrictlyAfterACursorThatSurvivesEncoding() {
        Object key = factory.decodeKey(factory.encodeKey("p09"));
        List<SourceRecord> rest = readAll(people(null), ReadRequest.all(5).resumingAfter(new SourceCursor(null, key)));
        assertThat(rest).hasSize(16);
        assertThat(rest.get(0).key()).isEqualTo("p10");
    }

    @Test
    void objectIdKeysPageAndEncodeAsObjectIds() {
        SourceSpec oid = new SourceSpec("mongodb", "m", "oid", null, List.of(), null, "_id", null, null, null, null, null);
        List<SourceRecord> rows = readAll(oid, ReadRequest.all(2));
        assertThat(rows).hasSize(6);
        Object decoded = factory.decodeKey(factory.encodeKey(rows.get(2).key()));
        assertThat(decoded).isEqualTo(rows.get(2).key()).isInstanceOf(ObjectId.class);
        assertThat(readAll(oid, ReadRequest.all(2).resumingAfter(new SourceCursor(null, decoded)))).hasSize(3);
    }

    @Test
    void filtersByTenantAndByTheStaticFilter() {
        assertThat(readAll(people(null), new ReadRequest(null, null, false, "org-b", null, 3))).hasSize(12)
                .allSatisfy(r -> assertThat(r.values()).containsEntry("tenantId", "org-b"));
        assertThat(readAll(people("{\"deleted\": {\"$ne\": true}}"), ReadRequest.all(7))).extracting(SourceRecord::key).doesNotContain("p24");
    }

    @Test
    void updatedAtRangeOrdersByUpdatedAtThenKeyAndHandlesTies() {
        Instant from = BASE.plusSeconds(60);
        Instant to = BASE.plusSeconds(180);
        List<SourceRecord> rows = readAll(people(null), new ReadRequest(from, to, true, null, null, 3));
        assertThat(rows).extracting(SourceRecord::key).containsExactly("p05", "p06", "p07", "p08", "p09", "p10", "p11", "p12", "p13", "p14");
        assertThat(rows.get(0).updatedAt()).isEqualTo(from);
        List<SourceRecord> rest = readAll(people(null), new ReadRequest(null, null, true, null, new SourceCursor(from, "p07"), 2));
        assertThat(rest.get(0).key()).isEqualTo("p08");
        assertThat(rest).extracting(SourceRecord::key).doesNotContain("pnull", "p05", "p06", "p07");
    }

    @Test
    void existingKeysFindsStringAndObjectIdKeysWithTheStaticFilter() {
        assertThat(factory.existingKeys(people(null), List.of("p01", "gone", "{\"$ne\": 1}"))).containsExactly("p01");
        assertThat(factory.existingKeys(people("{\"deleted\": {\"$ne\": true}}"), List.of("p24", "p23"))).containsExactly("p23");
        SourceSpec oid = new SourceSpec("mongodb", "m", "oid", null, List.of(), null, "_id", null, null, null, null, null);
        assertThat(factory.existingKeys(oid, List.of(OBJECT_IDS.get(0).toHexString(), "0123456789abcdef01234567")))
                .containsExactly(OBJECT_IDS.get(0).toHexString());
    }

    @Test
    void theArchiveCollectionIsReadLikeTheActiveOne() {
        SourceSpec archive = new SourceSpec("mongodb", "m", "people", null, List.of(), null, "_id", "tenantId", null, null, "people_arch", null)
                .asArchive();
        assertThat(readAll(archive, ReadRequest.all(10))).extracting(SourceRecord::key).containsExactly("old1");
    }

    @Test
    void theSupportingIndexCheckPassesOrFails() {
        factory.verifyUpdatedAtIndex(people(null));
        SourceSpec unindexed = new SourceSpec("mongodb", "m", "unindexed", null, List.of(), null, "_id", null, "changedAt", IndexCheck.ENFORCE,
                null, null);
        assertThatThrownBy(() -> factory.verifyUpdatedAtIndex(unindexed)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no usable index starting with changedAt");
    }

    @Test
    void hostileFiltersAndNamesAreRefusedBeforeAnyRead() {
        for (String bad : new String[] {"{\"$where\": \"sleep(1000)\"}", "{\"a\": {\"$function\": {}}}", "{\"$expr\": {\"$eq\": [1,1]}}",
                "not json"}) {
            assertThatThrownBy(() -> factory.validate(people(bad))).as(bad).isInstanceOf(InvalidJobException.class);
        }
        SourceSpec badCollection = new SourceSpec("mongodb", "m", "people$admin", null, List.of(), null, "_id", null, null, null, null, null);
        assertThatThrownBy(() -> factory.validate(badCollection)).isInstanceOf(InvalidJobException.class);
        SourceSpec system = new SourceSpec("mongodb", "m", "system.users", null, List.of(), null, "_id", null, null, null, null, null);
        assertThatThrownBy(() -> factory.validate(system)).isInstanceOf(InvalidJobException.class);
        SourceSpec badField = new SourceSpec("mongodb", "m", "people", null, List.of(), null, "_id", "tenant$Id", null, null, null, null);
        assertThatThrownBy(() -> factory.validate(badField)).isInstanceOf(InvalidJobException.class);
    }

    @Test
    void aConnectionWithoutAUriFailsWithAHint() {
        MongoConnections empty = new MongoConnections(Map.of("e", new ConnectionSpec("e", "mongodb", "", null, null, "db", null, Map.of())));
        assertThatThrownBy(() -> empty.database("e")).isInstanceOf(InvalidJobException.class).hasMessageContaining("no uri");
    }
}
