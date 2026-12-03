package com.railcab.searchsync;

import static org.assertj.core.api.Assertions.assertThat;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.railcab.searchsync.adapter.in.cli.SyncRunner;
import com.railcab.searchsync.support.EmbeddedDatabases;
import com.railcab.searchsync.support.FakeElasticsearchServer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The whole application, no mocks: Spring Batch on a persistent PostgreSQL metadata database, the shipped job definitions
 * reading a real MongoDB and a real PostgreSQL (both embedded, no Docker), writing through the real Elasticsearch client into
 * a local HTTP stub of Elasticsearch. Each test launches jobs through {@link SyncRunner} exactly as the command line does
 * and checks the exit code.
 */
@SpringBootTest(classes = SearchSyncApplication.class, properties = {
        "searchsync.launch.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "searchsync.jobs.uam-user-mongo.tuning.chunk-size=2",
        "searchsync.jobs.uam-user-postgres.tuning.chunk-size=2",
        "searchsync.jobs.uam-user-mongo.tuning.retry-limit=0",
        "searchsync.jobs.uam-user-mongo.tuning.backoff-initial=50ms",
        "searchsync.jobs.uam-user-mongo.tuning.backoff-max=100ms"})
class EndToEndTest {

    private static final Instant T1 = Instant.parse("2026-05-01T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-05-01T10:00:00Z");
    private static final Instant T3 = Instant.parse("2026-05-01T12:00:00Z");
    private static final String INDEX = "railcab-search";

    private static FakeElasticsearchServer es;
    private static MongoClient mongoClient;
    private static JdbcTemplate sourceDb;
    private static JdbcTemplate metaDb;

    @Autowired
    private SyncRunner runner;

    @BeforeAll
    static void infrastructure() throws Exception {
        if (es == null) {
            es = new FakeElasticsearchServer();
        }
        mongoClient = MongoClients.create(EmbeddedDatabases.mongoUri());
        sourceDb = new JdbcTemplate(EmbeddedDatabases.postgresDataSource("uam_e2e"));
        metaDb = new JdbcTemplate(EmbeddedDatabases.postgresDataSource("meta_e2e"));
        sourceDb.execute("CREATE TABLE IF NOT EXISTS uam_users (id VARCHAR(64) PRIMARY KEY, tenant_id VARCHAR(64), user_name VARCHAR(64), "
                + "email VARCHAR(100), country_code VARCHAR(10), number VARCHAR(30), status VARCHAR(20), display_name VARCHAR(100), "
                + "first_name VARCHAR(50), middle_name VARCHAR(50), last_name VARCHAR(50), created_at TIMESTAMP, updated_at TIMESTAMP)");
        sourceDb.execute("CREATE TABLE IF NOT EXISTS uam_user_roles (user_id VARCHAR(64), role_code VARCHAR(50), idx INT)");
    }

    @AfterAll
    static void shutdown() {
        mongoClient.close();
        es.close();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        if (es == null) {
            es = new FakeElasticsearchServer();
        }
        registry.add("spring.elasticsearch.uris", () -> es.url());
        registry.add("spring.datasource.url", () -> EmbeddedDatabases.postgresUrl("meta_e2e"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("UAM_MONGODB_URI", EmbeddedDatabases::mongoUri);
        registry.add("UAM_MONGODB_DATABASE", () -> "uam_e2e");
        registry.add("UAM_POSTGRES_URL", () -> EmbeddedDatabases.postgresUrl("uam_e2e"));
        registry.add("UAM_POSTGRES_USERNAME", () -> "postgres");
        registry.add("UAM_POSTGRES_PASSWORD", () -> "postgres");
    }

    private MongoDatabase mongo() {
        return mongoClient.getDatabase("uam_e2e");
    }

    @BeforeEach
    void freshData() {
        mongo().getCollection("uam_users").drop();
        mongo().getCollection("uam_users").createIndex(new Document("audit.updatedAt", 1).append("_id", 1));
        user("u1", "org-1", "asha", "Asha", "Rao", T1);
        user("u2", "org-1", "bala", "Bala", "Iyer", T2);
        user("u3", "org-2", "chitra", "Chitra", "Nair", T3);
        sourceDb.update("DELETE FROM uam_user_roles");
        sourceDb.update("DELETE FROM uam_users");
        sqlUser("u1", "org-1", "asha", "Asha", "Rao", T1);
        sqlUser("u2", "org-1", "bala", "Bala", "Iyer", T2);
        sqlUser("u3", "org-2", "chitra", "Chitra", "Nair", T3);
        sourceDb.update("INSERT INTO uam_user_roles VALUES ('u1', 'ADMIN', 0), ('u1', 'AUDITOR', 1)");
        es.indices.clear();
        es.createdBodies.clear();
        es.bulkBodies.clear();
        es.bulkStatuses.clear();
        es.itemStatuses.clear();
        es.bulkRequests = 0;
        metaDb.update("DELETE FROM searchsync_watermark");
        metaDb.update("DELETE FROM searchsync_rejected");
    }

    private void user(String id, String tenant, String userName, String first, String last, Instant updated) {
        mongo().getCollection("uam_users").insertOne(new Document("_id", id).append("tenantId", tenant).append("userName", userName)
                .append("email", userName + "@example.com").append("status", "ACTIVE")
                .append("phoneNumber", new Document("countryCode", "+91").append("number", "98765 4321" + id.charAt(1)))
                .append("fullName", new Document("firstName", first).append("middleName", "").append("lastName", last))
                .append("roles", id.equals("u1") ? List.of("ADMIN", "AUDITOR") : List.of())
                .append("audit", new Document("createdAt", Date.from(updated)).append("updatedAt", Date.from(updated))));
    }

    private void sqlUser(String id, String tenant, String userName, String first, String last, Instant updated) {
        LocalDateTime at = LocalDateTime.ofInstant(updated, ZoneOffset.UTC);
        sourceDb.update("INSERT INTO uam_users VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', NULL, ?, '', ?, ?, ?)", id, tenant, userName,
                userName + "@example.com", "+91", "98765 4321" + id.charAt(1), first, last, at, at);
    }

    private int run(String... args) {
        return runner.execute(new DefaultApplicationArguments(args));
    }

    private Map<String, Map<String, Object>> snapshot() {
        Map<String, Map<String, Object>> copy = new LinkedHashMap<>();
        es.index(INDEX).forEach((id, doc) -> {
            Map<String, Object> d = new LinkedHashMap<>(doc);
            d.remove("updatedAt");
            copy.put(id, d);
        });
        return copy;
    }

    @Test
    void aFullRunCreatesTheIndexWritesTheDocumentsAndRecordsTheWatermark() {
        assertThat(run("--job=uam-user-mongo", "--mode=FULL")).isZero();
        assertThat(es.indices).containsKey(INDEX);
        assertThat(es.createdBodies.get(INDEX).path("mappings").path("properties").path("text1").path("fields").path("keyword").path("type").asText())
                .isEqualTo("keyword");
        assertThat(es.index(INDEX)).containsOnlyKeys("user:u1", "user:u2", "user:u3");
        Map<String, Object> u1 = es.index(INDEX).get("user:u1");
        assertThat(u1).containsEntry("model", "USER").containsEntry("modelKey", "u1").containsEntry("ownerKey", "org-1")
                .containsEntry("text1", "asha").containsEntry("text2", "asha@example.com").containsEntry("text3", "919876543211")
                .containsEntry("text4", "ACTIVE").containsEntry("text5", "org-1").containsEntry("text7", "Asha Rao")
                .containsEntry("text8", "ADMIN,AUDITOR");
        assertThat(es.index(INDEX).get("user:u3")).containsEntry("ownerKey", "org-2");
        assertThat(es.index(INDEX).get("user:u2")).doesNotContainKey("text8");
        assertThat(metaDb.queryForObject("SELECT watermark FROM searchsync_watermark WHERE job_name = 'uam-user-mongo' AND scope = '*'",
                java.time.OffsetDateTime.class).toInstant()).isEqualTo(T3);
        assertThat(es.bulkRequests).as("three users in chunks of two").isEqualTo(2);
        assertThat(metaDb.queryForObject("SELECT COUNT(*) FROM batch_job_instance WHERE job_name = 'searchsync.uam-user-mongo'", Integer.class))
                .isPositive();
    }

    @Test
    void theSqlJobProducesTheSameDocumentsAsTheMongoJob() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        Map<String, Map<String, Object>> fromMongo = snapshot();
        es.index(INDEX).clear();
        assertThat(run("--job=uam-user-postgres")).isZero();
        assertThat(snapshot()).isEqualTo(fromMongo);
        assertThat(es.index(INDEX).get("user:u1")).containsEntry("text8", "ADMIN,AUDITOR").containsEntry("text7", "Asha Rao");
    }

    @Test
    void userJobsMergeAndLeaveTheFieldsAnotherWriterAdded() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        es.index(INDEX).get("user:u2").put("text9", "RIDER_WEB");
        es.index(INDEX).get("user:u2").put("text10", "dept-1");
        assertThat(run("--job=uam-user-mongo")).isZero();
        assertThat(es.index(INDEX).get("user:u2")).containsEntry("text9", "RIDER_WEB").containsEntry("text10", "dept-1")
                .containsEntry("text1", "bala");
        assertThat(es.bulkBodies).anyMatch(body -> body.contains("\"update\"") && body.contains("doc_as_upsert"));
    }

    @Test
    void anIncrementalRunSendsWhatChangedPlusTheOverlapAndAdvancesTheWatermark() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        es.bulkBodies.clear();
        Instant later = Instant.parse("2026-05-02T09:00:00Z");
        mongo().getCollection("uam_users").updateOne(new Document("_id", "u2"),
                new Document("$set", new Document("userName", "bala.iyer").append("audit.updatedAt", Date.from(later))));
        assertThat(run("--job=uam-user-mongo", "--mode=INCREMENTAL")).isZero();
        assertThat(es.bulkBodies).hasSize(1);
        // u3 sits exactly at the stored watermark, inside the 10 minute overlap window, so it is read again (harmlessly)
        assertThat(es.bulkBodies.get(0)).contains("user:u2").contains("user:u3").doesNotContain("user:u1");
        assertThat(es.index(INDEX).get("user:u2")).containsEntry("text1", "bala.iyer");
        assertThat(metaDb.queryForObject("SELECT watermark FROM searchsync_watermark WHERE job_name = 'uam-user-mongo'",
                java.time.OffsetDateTime.class).toInstant()).isEqualTo(later);
    }

    @Test
    void anIncrementalRunWithoutAWatermarkIsRefusedAndWritesNothing() {
        es.index(INDEX);
        assertThat(run("--job=uam-user-mongo", "--mode=INCREMENTAL")).isEqualTo(1);
        assertThat(es.bulkRequests).isZero();
    }

    @Test
    void aDateRangeRunSendsOnlyTheRowsInTheWindow() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        es.bulkBodies.clear();
        assertThat(run("--job=uam-user-mongo", "--mode=DATE_RANGE", "--from=2026-05-01T07:00:00Z", "--to=2026-05-01T09:00:00Z")).isZero();
        assertThat(es.bulkBodies).hasSize(1);
        assertThat(es.bulkBodies.get(0)).contains("user:u1").doesNotContain("user:u2");
    }

    @Test
    void aDateRangeRunNeverCreatesTheIndex() {
        assertThat(run("--job=uam-user-mongo", "--mode=DATE_RANGE", "--from=2026-05-01", "--to=2026-05-02")).isEqualTo(1);
        assertThat(es.indices).isEmpty();
    }

    @Test
    void aDryRunReadsAndValidatesButWritesNothingAndKeepsTheWatermark() {
        assertThat(run("--job=uam-user-mongo", "--dry-run")).isZero();
        assertThat(es.bulkRequests).isZero();
        assertThat(es.indices).isEmpty();
        assertThat(metaDb.queryForObject("SELECT COUNT(*) FROM searchsync_watermark", Integer.class)).isZero();
    }

    @Test
    void aRowThatCannotBecomeADocumentIsRejectedRecordedAndFailsTheRunWithExitThree() {
        mongo().getCollection("uam_users").insertOne(new Document("_id", "k".repeat(600)).append("tenantId", "org-1").append("userName", "x")
                .append("audit", new Document("updatedAt", Date.from(T1))));
        assertThat(run("--job=uam-user-mongo", "--run-key=reject-1")).isEqualTo(3);
        assertThat(es.index(INDEX)).containsKeys("user:u1", "user:u2", "user:u3");
        List<Map<String, Object>> rejected = metaDb.queryForList("SELECT * FROM searchsync_rejected WHERE run_id = 'reject-1'");
        assertThat(rejected).hasSize(1);
        assertThat(rejected.get(0)).containsEntry("stage", "PROCESS").containsEntry("reason", "ID_EXCEEDS_512_BYTES")
                .containsEntry("job_name", "uam-user-mongo").containsEntry("model", "USER");
        assertThat(metaDb.queryForObject("SELECT COUNT(*) FROM searchsync_watermark", Integer.class)).as("never advanced").isZero();
    }

    @Test
    void aFailedRunRestartsWithTheSameRunKeyFromItsLastCommittedChunk() {
        es.bulkStatuses.addAll(List.of(200, 400));
        assertThat(run("--job=uam-user-mongo", "--run-key=restart-1")).isEqualTo(1);
        assertThat(es.index(INDEX)).containsOnlyKeys("user:u1", "user:u2");
        assertThat(metaDb.queryForObject("SELECT COUNT(*) FROM searchsync_watermark", Integer.class)).as("a failed run never advances").isZero();
        es.bulkBodies.clear();
        assertThat(run("--job=uam-user-mongo", "--run-key=restart-1")).isZero();
        assertThat(es.bulkBodies).as("only the unfinished chunk is sent again").hasSize(1);
        assertThat(es.bulkBodies.get(0)).contains("user:u3").doesNotContain("user:u1").doesNotContain("user:u2");
        assertThat(es.index(INDEX)).containsOnlyKeys("user:u1", "user:u2", "user:u3");
        assertThat(metaDb.queryForObject("SELECT COUNT(*) FROM searchsync_watermark", Integer.class)).isEqualTo(1);
    }

    @Test
    void reconcileIsADryRunByDefaultAndDeletesOnlyTheJobsOwnStaleDocumentsWhenConfirmed() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        es.index(INDEX).put("role:r1", new LinkedHashMap<>(Map.of("model", "ROLE", "modelKey", "u3", "ownerKey", "org-2")));
        mongo().getCollection("uam_users").deleteOne(new Document("_id", "u3"));
        es.bulkBodies.clear();
        assertThat(run("--job=uam-user-mongo", "--mode=RECONCILE")).isZero();
        assertThat(es.index(INDEX)).containsKey("user:u3");
        assertThat(run("--job=uam-user-mongo", "--mode=RECONCILE", "--confirm")).isZero();
        assertThat(es.index(INDEX)).doesNotContainKey("user:u3").containsKeys("user:u1", "user:u2", "role:r1");
    }

    @Test
    void reconcileScopedToATenantLeavesOtherTenantsAlone() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        mongo().getCollection("uam_users").deleteOne(new Document("_id", "u3"));
        mongo().getCollection("uam_users").deleteOne(new Document("_id", "u2"));
        assertThat(run("--job=uam-user-mongo", "--mode=RECONCILE", "--confirm", "--tenant=org-1")).isZero();
        assertThat(es.index(INDEX)).doesNotContainKey("user:u2").containsKeys("user:u1", "user:u3");
    }

    @Test
    void parityPassesOnAFreshSyncAndFailsWithExitFiveAfterDrift() {
        assertThat(run("--job=uam-user-mongo")).isZero();
        assertThat(run("--job=uam-user-mongo", "--mode=PARITY")).isZero();
        es.index(INDEX).get("user:u1").put("text1", "tampered");
        assertThat(run("--job=uam-user-mongo", "--mode=PARITY")).isEqualTo(5);
    }

    @Test
    void badInputsEndWithExitCodeTwoBeforeAnythingIsReadOrWritten() {
        assertThat(run("--job=no-such-job")).isEqualTo(2);
        assertThat(run("--job=uam-user-mongo", "--mode=DATE_RANGE")).isEqualTo(2);
        assertThat(run("--job=uam-user-mongo", "--mode=FULL", "--confirm")).isEqualTo(2);
        assertThat(run()).isEqualTo(2);
        assertThat(es.bulkRequests).isZero();
        assertThat(es.indices).isEmpty();
    }

    @Test
    void aSourceThatIsNotConfiguredIsAnInvalidJobNotACrash() {
        assertThat(run("--job=dms-document-mongo")).isEqualTo(2);
        assertThat(es.indices).as("nothing was created before the problem was found").isEmpty();
    }

    @Test
    void severalJobsRunInOneProcessAndTheWorstResultWins() {
        assertThat(run("--job=uam-user-mongo,uam-user-postgres")).isZero();
        assertThat(run("--job=uam-user-mongo,no-such-job")).isEqualTo(2);
    }

    @Test
    void listJobsPrintsTheCatalogAndExitsClean() {
        assertThat(run("--list-jobs")).isZero();
    }
}
