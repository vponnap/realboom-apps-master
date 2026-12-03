package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.convert.DefaultDbRefResolver;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.railcab.config.qa.adapter.out.mongo.QaDocumentDocument;
import com.railcab.config.qa.adapter.out.mongo.QaDocumentMongoAdapter;
import com.railcab.config.qa.adapter.out.mongo.QaEndpointDocument;
import com.railcab.config.qa.adapter.out.mongo.QaEndpointMongoAdapter;
import com.railcab.config.qa.adapter.out.mongo.QaMongoIndexMigration;
import com.railcab.config.qa.adapter.out.mongo.QaStudioCaseDocument;
import com.railcab.config.qa.adapter.out.mongo.QaStudioCaseMongoAdapter;
import com.railcab.config.qa.adapter.out.mongo.QaStudioCounterDocument;
import com.railcab.config.qa.adapter.out.mongo.QaRunDocument;
import com.railcab.config.qa.adapter.out.mongo.QaRunMongoAdapter;
import com.railcab.config.qa.adapter.out.mongo.QaTestCaseDocument;
import com.railcab.config.qa.adapter.out.mongo.QaTestCaseMongoAdapter;
import com.railcab.config.qa.adapter.out.mongo.QaTestSetDocument;
import com.railcab.config.qa.adapter.out.mongo.QaTestSetMongoAdapter;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaEvidence;
import com.railcab.config.qa.domain.QaTestCaseResult;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaFacetRow;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseFilter;
import com.railcab.config.qa.domain.QaTestCaseResult;
import com.railcab.config.qa.domain.QaTestSet;

import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.reverse.TransitionWalker;

/**
 * The MongoDB adapters of the QA dashboard against a real, embedded MongoDB (the binaries are downloaded once, no Docker
 * needed): filters, paging, the unique indexes (build + workspace, test case key, test set name), versions, old documents
 * and the index migration. Skipped, with the reason, where an embedded MongoDB cannot start (for example an ARM build
 * server without a matching binary); the JPA adapters of the same ports are covered by the HTTP tests.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QaMongoAdaptersTest {

    private static final Instant T1 = Instant.parse("2026-10-20T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-21T08:00:00Z");
    private static final Instant T3 = Instant.parse("2026-10-22T08:00:00Z");

    private TransitionWalker.ReachedState<RunningMongodProcess> mongod;
    private MongoClient client;
    private MongoTemplate template;
    private QaRunMongoAdapter runs;
    private QaTestCaseMongoAdapter cases;
    private QaTestSetMongoAdapter sets;
    private QaDocumentMongoAdapter documents;
    private QaEndpointMongoAdapter endpoints;
    private QaStudioCaseMongoAdapter studio;

    @BeforeAll
    void startMongo() {
        try {
            mongod = Mongod.instance().start(Version.Main.V7_0);
        } catch (RuntimeException e) {
            assumeTrue(false, "embedded MongoDB cannot start here: " + e.getMessage());
        }
        var address = mongod.current().getServerAddress();
        client = MongoClients.create("mongodb://" + address.getHost() + ":" + address.getPort());
        var factory = new SimpleMongoClientDatabaseFactory(client, "qa_adapters_test");
        MongoMappingContext context = new MongoMappingContext();
        context.setAutoIndexCreation(true);
        MongoCustomConversions conversions = new MongoCustomConversions(List.of());
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        MappingMongoConverter converter = new MappingMongoConverter(new DefaultDbRefResolver(factory), context);
        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();
        template = new MongoTemplate(factory, converter);
        // loading the entities makes the template create the indexes declared on them
        context.getPersistentEntity(QaRunDocument.class);
        context.getPersistentEntity(QaTestCaseDocument.class);
        context.getPersistentEntity(QaTestSetDocument.class);
        runs = new QaRunMongoAdapter(template);
        cases = new QaTestCaseMongoAdapter(template);
        sets = new QaTestSetMongoAdapter(template);
        documents = new QaDocumentMongoAdapter(template);
        endpoints = new QaEndpointMongoAdapter(template);
        studio = new QaStudioCaseMongoAdapter(template);
        context.getPersistentEntity(QaStudioCaseDocument.class);
        context.getPersistentEntity(QaEndpointDocument.class);
    }

    @AfterAll
    void stopMongo() {
        if (client != null) {
            client.close();
        }
        if (mongod != null) {
            mongod.close();
        }
    }

    @BeforeEach
    void clean() {
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaRunDocument.class);
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaTestCaseDocument.class);
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaTestSetDocument.class);
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaDocumentDocument.class);
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaEndpointDocument.class);
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaStudioCaseDocument.class);
        template.remove(new org.springframework.data.mongodb.core.query.Query(), QaStudioCounterDocument.class);
    }

    // ---- runs ----

    private static QaRun run(String id, String env, String job, int build, String workspace, String suite, String release,
                             Instant at, String testSetId) {
        QaRunSummary s = new QaRunSummary(id, env, "@regression", "PASSED", 1, 1, 0, 0, 100, at, job, build, "https://j/1", null, at,
                release, suite, workspace, testSetId, "user-1", "https://reports.example/" + id);
        QaScenario sc = new QaScenario("f.feature", "n", List.of("@a"), null, "PASSED", 1, null, "ROU_RW_001", "riderweb:a.b",
                "riderweb", "uam", "a.b", null);
        return new QaRun(s, List.of(sc));
    }

    @Test
    void aRunIsStoredWithItsDashboardFieldsAndFoundById() {
        runs.save(run("r1", "qa", "job", 1, "UI", "REGRESSION", "QA_REG_OCT20_R1", T1, "set-1"));
        QaRun found = runs.findById("r1").orElseThrow();
        assertThat(found.summary().release()).isEqualTo("QA_REG_OCT20_R1");
        assertThat(found.summary().suite()).isEqualTo("REGRESSION");
        assertThat(found.summary().workspace()).isEqualTo("UI");
        assertThat(found.summary().testSetId()).isEqualTo("set-1");
        assertThat(found.summary().triggeredBy()).isEqualTo("user-1");
        assertThat(found.summary().reportUrl()).isEqualTo("https://reports.example/r1");
        assertThat(found.scenarios().get(0).testKey()).isEqualTo("riderweb:a.b");
        assertThat(found.scenarios().get(0).tcId()).isEqualTo("ROU_RW_001");
        assertThat(runs.findById("missing")).isEmpty();
    }

    @Test
    void theBuildKeyIncludesTheWorkspace() {
        runs.save(run("r1", "qa", "job", 7, "UI", "REGRESSION", "R", T1, null));
        runs.save(run("r2", "qa", "job", 7, "API", "REGRESSION", "R", T1, null));
        assertThat(runs.findByBuild("qa", "job", 7, "UI")).get().extracting(QaRunSummary::id).isEqualTo("r1");
        assertThat(runs.findByBuild("qa", "job", 7, "API")).get().extracting(QaRunSummary::id).isEqualTo("r2");
        assertThat(runs.findByBuild("qa", "job", 8, "UI")).isEmpty();
        assertThat(runs.findAnyByBuild("qa", "job", 7)).isPresent();
        assertThat(runs.findAnyByBuild("qa", "job", 99)).isEmpty();
        assertThatThrownBy(() -> runs.save(run("r3", "qa", "job", 7, "UI", "REGRESSION", "R", T1, null)))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void aRunStoredBeforeTheDashboardReadsAsLegacyOtherApi() {
        template.getCollection("config_qa_run").insertOne(new Document("_id", "old").append("environment", "qa")
                .append("tags", "@A10").append("status", "PASSED").append("total", 1).append("passed", 1).append("failed", 0)
                .append("skipped", 0).append("durationMs", 5L).append("startedAt", java.util.Date.from(T1))
                .append("jenkinsJob", "old-job").append("jenkinsBuildNumber", 3).append("createdAt", java.util.Date.from(T1))
                .append("scenarios", List.of()));
        QaRunSummary old = runs.findById("old").orElseThrow().summary();
        assertThat(old.release()).isEqualTo("LEGACY");
        assertThat(old.suite()).isEqualTo("OTHER");
        assertThat(old.workspace()).isEqualTo("API");
        assertThat(runs.findByBuild("qa", "old-job", 3, "API")).isPresent();
        assertThat(runs.findByBuild("qa", "old-job", 3, "UI")).isEmpty();
        assertThat(runs.count(new QaRunFilter(null, "API", null, null, null, null))).isEqualTo(1);
        assertThat(runs.count(new QaRunFilter(null, "UI", null, null, null, null))).isZero();
    }

    @Test
    void runsAreFilteredPagedAndSortedNewestFirst() {
        runs.save(run("a", "qa", "j", 1, "UI", "REGRESSION", "R1", T1, null));
        runs.save(run("b", "qa", "j", 2, "UI", "SMOKE", "R2", T2, "set-1"));
        runs.save(run("c", "uat", "j", 3, "API", "REGRESSION", "R2", T3, "set-1"));
        assertThat(runs.findSummaries(QaRunFilter.all(), 0, 10)).extracting(QaRunSummary::id).containsExactly("c", "b", "a");
        assertThat(runs.findSummaries(QaRunFilter.all(), 1, 2)).extracting(QaRunSummary::id).containsExactly("a");
        assertThat(runs.findSummaries(QaRunFilter.all(), -1, 0)).hasSize(1);
        assertThat(runs.count(QaRunFilter.all())).isEqualTo(3);
        assertThat(runs.count(new QaRunFilter("qa", null, null, null, null, null))).isEqualTo(2);
        assertThat(runs.count(new QaRunFilter(null, "UI", "SMOKE", null, null, null))).isEqualTo(1);
        assertThat(runs.count(new QaRunFilter(null, null, null, "R2", null, null))).isEqualTo(2);
        assertThat(runs.count(new QaRunFilter(null, null, null, null, T2, T3))).isEqualTo(1);
        assertThat(runs.findRecent(QaRunFilter.all(), 2)).extracting(QaRunSummary::id).containsExactly("c", "b");
        assertThat(runs.findRecent(QaRunFilter.all(), 0)).hasSize(1);
    }

    @Test
    void runsOfTestSetsAreFoundNewestFirst() {
        runs.save(run("a", "qa", "j", 1, "UI", "REGRESSION", "R1", T1, "set-1"));
        runs.save(run("b", "qa", "j", 2, "UI", "REGRESSION", "R2", T2, "set-2"));
        runs.save(run("c", "qa", "j", 3, "UI", "REGRESSION", "R3", T3, null));
        assertThat(runs.findRecentByTestSets(List.of("set-1", "set-2"), 10)).extracting(QaRunSummary::id).containsExactly("b", "a");
        assertThat(runs.findRecentByTestSets(List.of(), 10)).isEmpty();
    }

    @Test
    void theOldBuildIndexIsDroppedAndDroppingTwiceIsHarmless() {
        var runCollection = template.indexOps("config_qa_run");
        runCollection.createIndex(new Index().named("ux_qa_run_build").on("environment", org.springframework.data.domain.Sort.Direction.ASC)
                .on("jenkinsJob", org.springframework.data.domain.Sort.Direction.ASC)
                .on("jenkinsBuildNumber", org.springframework.data.domain.Sort.Direction.ASC).unique());
        assertThat(runCollection.getIndexInfo()).extracting(i -> i.getName()).contains("ux_qa_run_build", "ux_qa_run_build_ws");
        QaMongoIndexMigration migration = new QaMongoIndexMigration(template);
        migration.dropOldRunIndex();
        assertThat(runCollection.getIndexInfo()).extracting(i -> i.getName()).doesNotContain("ux_qa_run_build")
                .contains("ux_qa_run_build_ws");
        migration.dropOldRunIndex();
        runs.save(run("x", "qa", "job", 1, "UI", "REGRESSION", "R", T1, null));
        runs.save(run("y", "qa", "job", 1, "API", "REGRESSION", "R", T1, null));
        assertThat(runs.count(QaRunFilter.all())).isEqualTo(2);
    }

    // ---- test cases ----

    private static QaTestCase testCase(String id, String workspace, String env, String key, String name, String module, String sub,
                                       List<String> suites, String status, Instant at, String release) {
        return new QaTestCase(id, workspace, env, "ROU_RW_" + id.substring(id.length() - 1) + "00", key, name, "riderweb", module,
                sub, suites, status, 3, 2, 1, 0, 120, at, "run-" + id, release, "https://reports.example/" + id,
                "FAILED".equals(status) ? "boom" : null, "FAILED".equals(status) ? "OTHER" : null, T1,
                List.of(new QaTestCaseResult("run-" + id, release, at, status, 120, null, "https://reports.example/" + id, null)));
    }

    private void seedCases() {
        cases.saveAll(List.of(
                testCase("c1", "UI", "qa", "riderweb:wallet.home", "Wallet home (50%)", "wallet", "wallet.home",
                        List.of("REGRESSION", "SMOKE"), "PASSED", T1, "R1"),
                testCase("c2", "UI", "qa", "riderweb:wallet.add", "Add money", "wallet", "wallet.add", List.of("REGRESSION"), "FAILED",
                        T2, "R2"),
                testCase("c3", "UI", "uat", "riderweb:uam.login", "Login (x) works", "uam", "uam.login", List.of("OTHER"), "SKIPPED",
                        T3, "R2"),
                testCase("c4", "API", "qa", "uam:login:ok", "API login", "uam", "login", List.of("REGRESSION"), "PASSED", T3, "R2")));
    }

    @Test
    void aTestCaseRoundTripsWithItsHistoryAndReportLink() {
        seedCases();
        QaTestCase c = cases.findById("c2").orElseThrow();
        assertThat(c.testKey()).isEqualTo("riderweb:wallet.add");
        assertThat(c.suites()).containsExactly("REGRESSION");
        assertThat(c.lastReportUrl()).isEqualTo("https://reports.example/c2");
        assertThat(c.failureCategory()).isEqualTo("OTHER");
        assertThat(c.history()).hasSize(1);
        assertThat(c.history().get(0).reportUrl()).isEqualTo("https://reports.example/c2");
        assertThat(c.history().get(0).startedAt()).isEqualTo(T2);
        assertThat(cases.findById("nope")).isEmpty();
    }

    @Test
    void testCasesAreFoundByWorkspaceEnvironmentAndKeys() {
        seedCases();
        assertThat(cases.findByKeys("UI", "qa", List.of("riderweb:wallet.home", "riderweb:uam.login", "x"))).extracting(QaTestCase::id)
                .containsExactly("c1");
        assertThat(cases.findByKeys("UI", "qa", List.of())).isEmpty();
    }

    @Test
    void theKeyIsUniquePerWorkspaceAndEnvironment() {
        seedCases();
        assertThatThrownBy(() -> cases.saveAll(List.of(testCase("c9", "UI", "qa", "riderweb:wallet.home", "dup", "wallet", "wallet.home",
                List.of("OTHER"), "PASSED", T1, "R1")))).isInstanceOf(DuplicateKeyException.class);
        cases.saveAll(List.of(testCase("c8", "UI", "dev", "riderweb:wallet.home", "other env", "wallet", "wallet.home",
                List.of("OTHER"), "PASSED", T1, "R1")));
        assertThat(cases.findById("c8")).isPresent();
    }

    @Test
    void searchFiltersPagesAndSortsNewestFirst() {
        seedCases();
        assertThat(cases.search(QaTestCaseFilter.of("UI"), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c3", "c2", "c1");
        assertThat(cases.search(QaTestCaseFilter.of("UI"), 0, 10).totalElements()).isEqualTo(3);
        assertThat(cases.search(QaTestCaseFilter.of("UI"), 1, 2).items()).extracting(QaTestCase::id).containsExactly("c1");
        assertThat(cases.search(QaTestCaseFilter.of("API"), 0, 10).totalElements()).isEqualTo(1);
        assertThat(cases.search(filter("UI", "qa", null, null, null, null, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(cases.search(filter("UI", null, "SMOKE", null, null, null, null, null), 0, 10).items()).extracting(QaTestCase::id)
                .containsExactly("c1");
        assertThat(cases.search(filter("UI", null, null, "wallet", null, null, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(cases.search(filter("UI", null, null, null, "uam.login", null, null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(cases.search(filter("UI", null, null, null, null, "FAILED", null, null), 0, 10).items()).extracting(QaTestCase::id)
                .containsExactly("c2");
        assertThat(cases.search(filter("UI", null, null, null, null, null, null, "R2"), 0, 10).totalElements()).isEqualTo(2);
        assertThat(cases.search(new QaTestCaseFilter("UI", null, null, null, null, null, null, null, T2, T3), 0, 10).items())
                .extracting(QaTestCase::id).containsExactly("c2");
    }

    @Test
    void textSearchIsCaseInsensitiveAndTakesSpecialCharactersLiterally() {
        seedCases();
        assertThat(cases.search(filter("UI", null, null, null, null, null, "ADD MONEY", null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(cases.search(filter("UI", null, null, null, null, null, "50%", null), 0, 10).items()).extracting(QaTestCase::id)
                .containsExactly("c1");
        assertThat(cases.search(filter("UI", null, null, null, null, null, "(x)", null), 0, 10).items()).extracting(QaTestCase::id)
                .containsExactly("c3");
        assertThat(cases.search(filter("UI", null, null, null, null, null, ".*", null), 0, 10).totalElements()).isZero();
        assertThat(cases.search(filter("UI", null, null, null, null, null, "wallet.home", null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(cases.search(filter("UI", null, null, null, null, null, "rou_rw_100", null), 0, 10).totalElements()).isEqualTo(1);
    }

    @Test
    void countsIgnoreTheStatusOfTheFilterAndFollowTheRest() {
        seedCases();
        var counts = cases.counts(filter("UI", null, null, null, null, "FAILED", null, null));
        assertThat(counts.passed()).isEqualTo(1);
        assertThat(counts.failed()).isEqualTo(1);
        assertThat(counts.skipped()).isEqualTo(1);
        assertThat(counts.total()).isEqualTo(3);
        assertThat(cases.counts(filter("UI", "qa", null, null, null, null, null, null)).total()).isEqualTo(2);
    }

    @Test
    void analysisAndFacetsAreCappedByTheLimit() {
        seedCases();
        assertThat(cases.findForAnalysis(QaTestCaseFilter.of("UI"), 2)).extracting(QaTestCase::id).containsExactly("c3", "c2");
        assertThat(cases.findForAnalysis(QaTestCaseFilter.of("UI"), 99)).hasSize(3);
        List<QaFacetRow> facets = cases.findFacetRows("UI", 10);
        assertThat(facets).extracting(QaFacetRow::module).containsExactlyInAnyOrder("wallet", "wallet", "uam");
        assertThat(facets).extracting(QaFacetRow::environment).contains("qa", "uat");
        assertThat(cases.findFacetRows("UI", 1)).hasSize(1);
    }

    @Test
    void aTestCaseCanBeDeleted() {
        seedCases();
        assertThat(cases.deleteById("c1")).isTrue();
        assertThat(cases.deleteById("c1")).isFalse();
        assertThat(cases.findById("c1")).isEmpty();
    }

    private static QaTestCaseFilter filter(String workspace, String env, String suite, String module, String sub, String status,
                                           String q, String release) {
        return new QaTestCaseFilter(workspace, env, suite, module, sub, status, q, release, null, null);
    }

    // ---- test sets ----

    private static QaTestSet set(String id, String name) {
        return new QaTestSet(id, name, "UI", "SMOKE", "@smoke", "d", "user-1", T1, T1, null);
    }

    @Test
    void aTestSetIsCreatedWithVersionZeroAndUpdatedWithTheVersionYouLoaded() {
        QaTestSet created = sets.save(set("s1", "Wallet"));
        assertThat(created.version()).isZero();
        QaTestSet changed = sets.save(new QaTestSet("s1", "Wallet 2", "API", "OTHER", "@a", "x", "user-1", T1, T2, created.version()));
        assertThat(changed.version()).isEqualTo(1);
        assertThat(sets.findById("s1")).get().extracting(QaTestSet::name).isEqualTo("Wallet 2");
        assertThatThrownBy(() -> sets.save(new QaTestSet("s1", "Stale", "UI", "SMOKE", "@a", "", "u", T1, T2, 0L)))
                .isInstanceOf(QaConflictException.class).hasMessageContaining("changed by someone else");
    }

    @Test
    void aTestSetNameIsUnique() {
        sets.save(set("s1", "Wallet"));
        assertThatThrownBy(() -> sets.save(set("s2", "Wallet"))).isInstanceOf(QaConflictException.class)
                .hasMessageContaining("name already exists");
        assertThat(sets.findByName("Wallet")).get().extracting(QaTestSet::id).isEqualTo("s1");
        assertThat(sets.findByName("Nope")).isEmpty();
    }

    @Test
    void testSetsAreListedByNameAndDeleted() {
        sets.save(set("s1", "B set"));
        sets.save(set("s2", "A set"));
        sets.save(set("s3", "C set"));
        assertThat(sets.findAll(10)).extracting(QaTestSet::name).containsExactly("A set", "B set", "C set");
        assertThat(sets.findAll(2)).hasSize(2);
        assertThat(sets.deleteById("s2")).isTrue();
        assertThat(sets.deleteById("s2")).isFalse();
        assertThat(sets.findById("s2")).isEmpty();
        assertThat(Set.copyOf(sets.findAll(10).stream().map(QaTestSet::id).toList())).containsExactlyInAnyOrder("s1", "s3");
    }

    // ---- documents (existing adapter, same store) ----

    @Test
    void documentsAreCreatedReplacedAndListedWithoutTheirContent() {
        documents.save(new QaDocument("plan", "Plan", "# v1", T1));
        documents.save(new QaDocument("plan", "Plan 2", "# v2", T2));
        documents.save(new QaDocument("pilot", "Pilot", "x", T3));
        assertThat(documents.findByName("plan")).get().extracting(QaDocument::markdown).isEqualTo("# v2");
        assertThat(documents.findByName("nope")).isEmpty();
        List<QaDocumentInfo> infos = documents.findInfos(null, 10);
        assertThat(infos).extracting(QaDocumentInfo::name).containsExactly("pilot", "plan");
        assertThat(infos.get(1).sizeBytes()).isEqualTo(4);
        assertThat(documents.findInfos(null, 1)).hasSize(1);
    }

    // ---- endpoint inventory ----

    private static QaEndpoint endpoint(String id, String method, String path, String module, String sub, boolean documented, long hits) {
        return new QaEndpoint(id, method, path, documented ? "P_" + id : null, documented ? 1 : null, "svc", module, sub, "READ", "text",
                documented, hits, hits * 2, hits > 0 ? T2 : null, hits > 0 ? "run-1" : null, hits > 0 ? List.of("k1", "k2") : List.of(), T1,
                documented ? T1 : null);
    }

    private void seedEndpoints() {
        endpoints.saveAll(List.of(endpoint("e1", "GET", "/api/v1/a/{id}", "ACCESS", "USERS", true, 3),
                endpoint("e2", "POST", "/api/v1/a", "ACCESS", "USERS", true, 0),
                endpoint("e3", "GET", "/api/v1/b", "CONFIG", "MASTER", true, 0),
                endpoint("e4", "GET", "/api/v1/ghost_%", "undocumented", "api", false, 1)));
    }

    @Test
    void endpointsAreStoredReadAndOrderedByModuleThenPath() {
        seedEndpoints();
        assertThat(endpoints.findAll(10)).extracting(QaEndpoint::id).containsExactly("e2", "e1", "e3", "e4");
        assertThat(endpoints.findAll(2)).hasSize(2);
        QaEndpoint e1 = endpoints.findById("e1").orElseThrow();
        assertThat(e1.mappedTestKeys()).containsExactly("k1", "k2");
        assertThat(e1.hitCount()).isEqualTo(3);
        assertThat(e1.lastHitAt()).isEqualTo(T2);
        assertThat(endpoints.findById("nope")).isEmpty();
        assertThat(endpoints.findById("e4").orElseThrow().privilegeName()).isNull();
    }

    @Test
    void endpointFiltersNarrowTheTable() {
        seedEndpoints();
        assertThat(endpoints.search(QaEndpointFilter.all(), 0, 10).totalElements()).isEqualTo(4);
        assertThat(endpoints.search(new QaEndpointFilter("ACCESS", null, null, null, null, null), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e2", "e1");
        assertThat(endpoints.search(new QaEndpointFilter(null, "MASTER", null, null, null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(endpoints.search(new QaEndpointFilter(null, null, "POST", null, null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(endpoints.search(new QaEndpointFilter(null, null, null, true, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(endpoints.search(new QaEndpointFilter(null, null, null, false, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(endpoints.search(new QaEndpointFilter(null, null, null, null, false, null), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e4");
        assertThat(endpoints.search(new QaEndpointFilter(null, null, null, null, null, "P_E3"), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e3");
        assertThat(endpoints.search(new QaEndpointFilter(null, null, null, null, null, "_%"), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e4");
        assertThat(endpoints.search(new QaEndpointFilter(null, null, null, null, null, "x_y"), 0, 10).totalElements()).isZero();
        assertThat(endpoints.search(QaEndpointFilter.all(), 1, 3).items()).hasSize(1);
    }

    @Test
    void endpointsAreReplacedByIdAndDeletedInBatches() {
        seedEndpoints();
        QaEndpoint e3 = endpoints.findById("e3").orElseThrow();
        endpoints.saveAll(List.of(e3.withHits(2, 5, T3, "run-9", List.of("k9"))));
        assertThat(endpoints.findById("e3").orElseThrow().mappedTestKeys()).containsExactly("k9");
        endpoints.deleteAllById(List.of("e1", "e2", "missing"));
        assertThat(endpoints.findAll(10)).extracting(QaEndpoint::id).containsExactly("e3", "e4");
        endpoints.deleteAllById(List.of());
        assertThat(endpoints.findAll(10)).hasSize(2);
    }

    @Test
    void theMethodAndPathAreUnique() {
        seedEndpoints();
        assertThatThrownBy(() -> endpoints.saveAll(List.of(endpoint("dup", "GET", "/api/v1/b", "CONFIG", "MASTER", true, 0))))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void testCasesAreFoundByKeyInAnyEnvironmentAndMoreThanAThousandRowsAreRead() {
        List<QaTestCase> many = new java.util.ArrayList<>();
        for (int i = 0; i < 1100; i++) {
            many.add(testCase("t" + i, "UI", "qa", "key-" + i, "name " + i, "wallet", "wallet.home", List.of("REGRESSION"), "PASSED", T1, "R1"));
        }
        many.add(testCase("u1", "UI", "uat", "key-1", "same key other env", "wallet", "wallet.home", List.of("REGRESSION"), "FAILED", T2, "R1"));
        cases.saveAll(many);
        assertThat(cases.findByKeysInWorkspace("UI", List.of("key-1", "key-2", "nope"))).hasSize(3);
        assertThat(cases.findByKeysInWorkspace("UI", List.of())).isEmpty();
        assertThat(cases.findByKeysInWorkspace("API", List.of("key-1"))).isEmpty();
        assertThat(cases.findForAnalysis(QaTestCaseFilter.of("UI"), 5000)).hasSize(1101);
        assertThat(cases.search(QaTestCaseFilter.of("UI"), 0, 5000).items()).hasSize(1101);
        assertThat(cases.findFacetRows("UI", 5000)).hasSize(1101);
    }

    // ---- test case studio ----

    private static QaStudioCase studioCase(String name, String module, String sub, String suite, boolean enabled, String path) {
        return new QaStudioCase("sc-" + name.replace(' ', '-'), 0, name, "description of " + name, module, sub, suite, enabled, "QA_ADMIN",
                "POST", path, new java.util.LinkedHashMap<>(java.util.Map.of("page", "0")),
                new java.util.LinkedHashMap<>(java.util.Map.of("Accept", "application/json")), "{\"a\":1}",
                List.of(new QaStudioAssertion("STATUS", null, null, List.of(200, 201)),
                        new QaStudioAssertion("JSON_PATH_EQUALS", "$.responseObject.name", null, "x"),
                        new QaStudioAssertion("MAX_TIME_MS", null, null, 3000)),
                null, "creator", T1, "creator", T1);
    }

    @Test
    void aStudioCaseRoundTripsWithItsNumberAndVersion() {
        QaStudioCase saved = studio.create(studioCase("Pay money", "wallet", "pay", "SMOKE", true, "/api/v1/wallet/pay"));
        assertThat(saved.number()).isEqualTo(1);
        assertThat(saved.tcId()).isEqualTo("ROU_ST_001");
        assertThat(saved.version()).isZero();
        QaStudioCase read = studio.findById(saved.id()).orElseThrow();
        assertThat(read.name()).isEqualTo("Pay money");
        assertThat(read.module()).isEqualTo("wallet");
        assertThat(read.enabled()).isTrue();
        assertThat(read.query()).containsEntry("page", "0");
        assertThat(read.headers()).containsEntry("Accept", "application/json");
        assertThat(read.body()).isEqualTo("{\"a\":1}");
        assertThat(read.assertions()).hasSize(3);
        assertThat(read.assertions().get(0).expected()).isEqualTo(List.of(200, 201));
        assertThat(read.assertions().get(1).path()).isEqualTo("$.responseObject.name");
        assertThat(((Number) read.assertions().get(2).expected()).intValue()).isEqualTo(3000);
        assertThat(read.createdAt()).isEqualTo(T1);
        assertThat(read.updatedBy()).isEqualTo("creator");
        assertThat(studio.findById("nope")).isEmpty();
    }

    @Test
    void studioNumbersGoUpAndAreNeverReusedAfterADelete() {
        QaStudioCase one = studio.create(studioCase("One", "uam", "", "SMOKE", false, "/api/a"));
        QaStudioCase two = studio.create(studioCase("Two", "uam", "", "SMOKE", false, "/api/b"));
        QaStudioCase three = studio.create(studioCase("Three", "uam", "", "SMOKE", false, "/api/c"));
        assertThat(List.of(one.number(), two.number(), three.number())).containsExactly(1, 2, 3);
        assertThat(studio.deleteById(three.id())).isTrue();
        assertThat(studio.deleteById(two.id())).isTrue();
        assertThat(studio.deleteById(two.id())).isFalse();
        assertThat(studio.create(studioCase("Four", "uam", "", "SMOKE", false, "/api/d")).number()).isEqualTo(4);
    }

    @Test
    void creatorsAtTheSameTimeNeverGetTheSameNumber() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(6);
        List<java.util.concurrent.Future<Integer>> numbers = new java.util.ArrayList<>();
        for (int i = 0; i < 24; i++) {
            String name = "Parallel " + i;
            numbers.add(pool.submit(() -> studio.create(studioCase(name, "uam", "", "SMOKE", false, "/api/p")).number()));
        }
        java.util.Set<Integer> distinct = new java.util.TreeSet<>();
        for (java.util.concurrent.Future<Integer> f : numbers) {
            distinct.add(f.get(60, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertThat(distinct).hasSize(24);
        assertThat(distinct.iterator().next()).isEqualTo(1);
        assertThat(distinct.stream().reduce((a, b) -> b).orElseThrow()).isEqualTo(24);
    }

    @Test
    void aStudioUpdateNeedsTheStoredVersion() {
        QaStudioCase saved = studio.create(studioCase("Pay money", "wallet", "pay", "SMOKE", false, "/api/v1/wallet/pay"));
        QaStudioCase edited = new QaStudioCase(saved.id(), saved.number(), "Pay more", "d", "wallet", "pay", "REGRESSION", true, "NONE", "GET",
                "/api/v1/wallet/more", new java.util.LinkedHashMap<>(), new java.util.LinkedHashMap<>(), null,
                List.of(new QaStudioAssertion("STATUS", null, null, List.of(200))), saved.version(), "creator", T1, "editor", T2);
        QaStudioCase updated = studio.update(edited);
        assertThat(updated.version()).isEqualTo(1);
        assertThat(updated.number()).isEqualTo(saved.number());
        assertThat(updated.name()).isEqualTo("Pay more");
        assertThat(updated.updatedBy()).isEqualTo("editor");
        assertThat(updated.body()).isNull();
        assertThat(updated.query()).isEmpty();
        assertThatThrownBy(() -> studio.update(edited)).isInstanceOf(QaConflictException.class).hasMessageContaining("changed by someone else");
        QaStudioCase missing = new QaStudioCase("gone", 9, "Gone", "d", "uam", "", "SMOKE", false, "NONE", "GET", "/api/x",
                new java.util.LinkedHashMap<>(), new java.util.LinkedHashMap<>(), null,
                List.of(new QaStudioAssertion("STATUS", null, null, List.of(200))), 0L, "c", T1, "c", T1);
        assertThatThrownBy(() -> studio.update(missing)).isInstanceOf(QaConflictException.class);
    }

    private void seedStudio() {
        studio.create(studioCase("Lists users", "uam", "users", "REGRESSION", true, "/api/v1/uam/users"));
        studio.create(studioCase("Pay money", "wallet", "pay", "SMOKE", true, "/api/v1/wallet/pay"));
        studio.create(studioCase("Read wallet 50% off", "wallet", "read", "SMOKE", false, "/api/v1/wallet/me_x"));
    }

    @Test
    void studioFiltersPageAndOrderByNumber() {
        seedStudio();
        assertThat(studio.search(QaStudioCaseFilter.all(), 0, 10).items()).extracting(QaStudioCase::number).containsExactly(1, 2, 3);
        assertThat(studio.search(QaStudioCaseFilter.all(), 0, 10).totalElements()).isEqualTo(3);
        assertThat(studio.search(QaStudioCaseFilter.all(), 1, 2).items()).extracting(QaStudioCase::number).containsExactly(3);
        assertThat(studio.search(new QaStudioCaseFilter("wallet", null, null, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(studio.search(new QaStudioCaseFilter(null, "read", null, null, null), 0, 10).items()).extracting(QaStudioCase::number)
                .containsExactly(3);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, "REGRESSION", null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, false, null), 0, 10).items()).extracting(QaStudioCase::number)
                .containsExactly(3);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, true, null), 0, 10).totalElements()).isEqualTo(2);
    }

    @Test
    void studioTextSearchFindsNameFragmentAndCaseNumberAndTakesWildcardsLiterally() {
        seedStudio();
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "MONEY"), 0, 10).items()).extracting(QaStudioCase::number)
                .containsExactly(2);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "wallet/me"), 0, 10).totalElements()).isEqualTo(1);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "ROU_ST_002"), 0, 10).items()).extracting(QaStudioCase::number)
                .containsExactly(2);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "rou_st_3"), 0, 10).items()).extracting(QaStudioCase::number)
                .containsExactly(3);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "50%"), 0, 10).items()).extracting(QaStudioCase::number)
                .containsExactly(3);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "me_x"), 0, 10).totalElements()).isEqualTo(1);
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "m%x"), 0, 10).totalElements()).isZero();
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "me.x"), 0, 10).totalElements()).isZero();
        assertThat(studio.search(new QaStudioCaseFilter(null, null, null, null, "ROU_ST_099"), 0, 10).totalElements()).isZero();
    }

    @Test
    void onlyEnabledStudioCasesAreExportedByNumberAndCapped() {
        seedStudio();
        assertThat(studio.findEnabled(10)).extracting(QaStudioCase::number).containsExactly(1, 2);
        assertThat(studio.findEnabled(1)).extracting(QaStudioCase::number).containsExactly(1);
        assertThat(studio.findEnabled(0)).hasSize(1);
        assertThat(studio.findEnabled(10).get(0).body()).isEqualTo("{\"a\":1}");
        assertThat(studio.findEnabled(10).get(0).assertions()).hasSize(3);
    }

    // ---- API documents and evidence ----

    @Test
    void documentsKeepTheirCategoryAndModuleAndCanBeListedByCategoryAndDeleted() {
        documents.save(new QaDocument("test-plan", "Plan", "# plan", T1));
        documents.save(new QaDocument("api-wallet", "Wallet API", "# wallet", T2, "API", "wallet"));
        documents.save(new QaDocument("api-uam", "UAM API", "# uam", T3, "API", "uam"));
        QaDocument api = documents.findByName("api-wallet").orElseThrow();
        assertThat(api.category()).isEqualTo("API");
        assertThat(api.module()).isEqualTo("wallet");
        assertThat(documents.findByName("test-plan").orElseThrow().category()).isEqualTo("QA");
        assertThat(documents.findByName("test-plan").orElseThrow().module()).isNull();
        assertThat(documents.findInfos(null, 10)).extracting(QaDocumentInfo::name).containsExactly("api-uam", "api-wallet", "test-plan");
        assertThat(documents.findInfos("API", 10)).extracting(QaDocumentInfo::name).containsExactly("api-uam", "api-wallet");
        assertThat(documents.findInfos("API", 10).get(0).module()).isEqualTo("uam");
        assertThat(documents.findInfos("API", 10).get(0).sizeBytes()).isEqualTo(5);
        assertThat(documents.findInfos("QA", 10)).extracting(QaDocumentInfo::name).containsExactly("test-plan");
        assertThat(documents.findInfos("API", 1)).hasSize(1);
        assertThat(documents.deleteByName("api-wallet")).isTrue();
        assertThat(documents.deleteByName("api-wallet")).isFalse();
        assertThat(documents.findByName("api-wallet")).isEmpty();
        assertThat(documents.findInfos("API", 10)).extracting(QaDocumentInfo::name).containsExactly("api-uam");
    }

    @Test
    void aReplacedDocumentChangesItsCategoryAndModule() {
        documents.save(new QaDocument("notes", "Notes", "a", T1));
        documents.save(new QaDocument("notes", "Notes", "b", T2, "API", "notes"));
        assertThat(documents.findByName("notes").orElseThrow().category()).isEqualTo("API");
        assertThat(documents.findInfos("QA", 10)).isEmpty();
    }

    @Test
    void evidenceOfAScenarioIsStoredAndReadBack() {
        QaRunSummary s = new QaRunSummary("ev-run", "qa", "@a", "PASSED", 2, 2, 0, 0, 100, T1, "job", 1, null, null, T1, "R", "REGRESSION", "UI", null,
                null, null);
        QaScenario withEvidence = new QaScenario("f", "with", List.of(), null, "PASSED", 1, null, null, "k1", null, "uam", "f",
                List.of(new QaEvidence("doc-1", "SCREEN", "Screenshot"), new QaEvidence("doc-2", "FAILURE", null)));
        QaScenario without = new QaScenario("f", "without", List.of(), null, "PASSED", 1, null, null, "k2", null, "uam", "f", null);
        runs.save(new QaRun(s, List.of(withEvidence, without)));
        QaRun read = runs.findById("ev-run").orElseThrow();
        assertThat(read.scenarios().get(0).evidence()).containsExactly(new QaEvidence("doc-1", "SCREEN", "Screenshot"),
                new QaEvidence("doc-2", "FAILURE", null));
        assertThat(read.scenarios().get(1).evidence()).isEmpty();
    }

    @Test
    void theHistoryOfATestCaseKeepsTheEvidenceOfEachResult() {
        QaTestCaseResult r1 = new QaTestCaseResult("run-1", "R1", T1, "FAILED", 10, "boom", null, List.of(new QaEvidence("doc-f", "FAILURE", "Failure")));
        QaTestCaseResult r2 = new QaTestCaseResult("run-2", "R2", T2, "PASSED", 10, null, null, null);
        QaTestCase c = new QaTestCase("ev-case", "UI", "qa", null, "ev-key", "Name", null, "uam", "sub", List.of("OTHER"), "PASSED", 2, 1, 1, 0, 10,
                T2, "run-2", "R2", null, null, null, T1, List.of(r2, r1));
        cases.saveAll(List.of(c));
        QaTestCase read = cases.findById("ev-case").orElseThrow();
        assertThat(read.history().get(0).evidence()).isEmpty();
        assertThat(read.history().get(1).evidence()).containsExactly(new QaEvidence("doc-f", "FAILURE", "Failure"));
    }

    @Test
    void documentsAndScenariosStoredBeforeTheNewFieldsReadAsQaAndWithoutEvidence() {
        template.getCollection("config_qa_document").insertOne(new Document("_id", "old-plan").append("title", "Old plan")
                .append("markdown", "# old").append("sizeBytes", 5).append("updatedAt", java.util.Date.from(T1)));
        assertThat(documents.findByName("old-plan").orElseThrow().category()).isEqualTo("QA");
        assertThat(documents.findInfos("QA", 10)).extracting(QaDocumentInfo::name).containsExactly("old-plan");
        assertThat(documents.findInfos("API", 10)).isEmpty();
        assertThat(documents.findInfos(null, 10).get(0).category()).isEqualTo("QA");
        template.getCollection("config_qa_run").insertOne(new Document("_id", "old-run").append("environment", "qa").append("tags", "")
                .append("status", "PASSED").append("total", 1).append("passed", 1).append("failed", 0).append("skipped", 0)
                .append("durationMs", 5L).append("startedAt", java.util.Date.from(T1)).append("jenkinsJob", "old").append("jenkinsBuildNumber", 9)
                .append("createdAt", java.util.Date.from(T1))
                .append("scenarios", List.of(new Document("feature", "f").append("name", "n").append("status", "PASSED").append("durationMs", 1))));
        assertThat(runs.findById("old-run").orElseThrow().scenarios().get(0).evidence()).isEmpty();
    }
}
