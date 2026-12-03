package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentRepository;
import com.railcab.config.qa.domain.QaEvidence;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaStudioCaseRepository;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaEndpointRepository;
import com.railcab.config.qa.domain.QaFacetRow;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseFilter;
import com.railcab.config.qa.domain.QaTestCaseRepository;
import com.railcab.config.qa.domain.QaTestCaseResult;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetRepository;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * The JPA adapters of the QA ports used directly (H2 in PostgreSQL mode), for what the HTTP tests do not reach: the
 * database-level conflicts, every filter, and the LIKE escaping of the text search. The Mongo adapters have the same
 * checks in {@link QaMongoAdaptersTest}.
 */
class QaJpaAdaptersTest extends ConfigIntegrationTest {

    private static final Instant T1 = Instant.parse("2026-10-20T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-21T08:00:00Z");
    private static final Instant T3 = Instant.parse("2026-10-22T08:00:00Z");

    @Autowired
    private QaRunRepository runs;
    @Autowired
    private QaTestCaseRepository cases;
    @Autowired
    private QaTestSetRepository sets;

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_qa_test_case");
        jdbc.update("delete from config_qa_test_set");
        jdbc.update("delete from config_qa_run");
        jdbc.update("delete from config_qa_document");
        jdbc.update("delete from config_qa_studio_case");
        jdbc.update("delete from config_qa_studio_counter");
    }

    // ---- runs ----

    private static QaRun run(String id, String env, int build, String workspace, String suite, String release, Instant at,
                             String testSetId) {
        QaRunSummary s = new QaRunSummary(id, env, "@regression", "PASSED", 1, 1, 0, 0, 100, at, "job", build, null, null, at,
                release, suite, workspace, testSetId, null, null);
        return new QaRun(s, List.of(new QaScenario("f", "n", List.of(), null, "PASSED", 1, null, null, "k", null, "uam", "f", null)));
    }

    @Test
    void runsAreFilteredByEveryField() {
        runs.save(run("a", "qa", 1, "UI", "REGRESSION", "R1", T1, null));
        runs.save(run("b", "qa", 2, "UI", "SMOKE", "R2", T2, "set-1"));
        runs.save(run("c", "uat", 3, "API", "REGRESSION", "R2", T3, "set-2"));
        assertThat(runs.count(QaRunFilter.all())).isEqualTo(3);
        assertThat(runs.count(new QaRunFilter("qa", null, null, null, null, null))).isEqualTo(2);
        assertThat(runs.count(new QaRunFilter(null, "API", null, null, null, null))).isEqualTo(1);
        assertThat(runs.count(new QaRunFilter(null, null, "SMOKE", null, null, null))).isEqualTo(1);
        assertThat(runs.count(new QaRunFilter(null, null, null, "R2", null, null))).isEqualTo(2);
        assertThat(runs.count(new QaRunFilter(null, null, null, null, T2, T3))).isEqualTo(1);
        assertThat(runs.count(new QaRunFilter(null, null, null, null, T2, null))).isEqualTo(2);
        assertThat(runs.findSummaries(QaRunFilter.all(), 0, 10)).extracting(QaRunSummary::id).containsExactly("c", "b", "a");
        assertThat(runs.findRecent(QaRunFilter.all(), 2)).extracting(QaRunSummary::id).containsExactly("c", "b");
        assertThat(runs.findRecentByTestSets(List.of("set-1", "set-2"), 10)).extracting(QaRunSummary::id).containsExactly("c", "b");
        assertThat(runs.findRecentByTestSets(List.of(), 10)).isEmpty();
        assertThat(runs.findRecentByTestSets(List.of("none"), 10)).isEmpty();
    }

    @Test
    void theNewestRunOfABuildIsFoundWhateverTheWorkspace() {
        runs.save(run("a", "qa", 7, "UI", "REGRESSION", "R1", T1, null));
        runs.save(run("b", "qa", 7, "API", "REGRESSION", "R1", T2, null));
        assertThat(runs.findAnyByBuild("qa", "job", 7)).get().extracting(QaRunSummary::id).isEqualTo("b");
        assertThat(runs.findAnyByBuild("qa", "job", 8)).isEmpty();
        assertThat(runs.findByBuild("qa", "job", 7, "UI")).get().extracting(QaRunSummary::id).isEqualTo("a");
        assertThat(runs.findByBuild("qa", "job", 7, "WEB")).isEmpty();
    }

    // ---- test cases ----

    private static QaTestCase testCase(String id, String key, String name, String module, String sub, String suites, String status,
                                       Instant at, String release, String tcId) {
        return new QaTestCase(id, "UI", "qa", tcId, key, name, "riderweb", module, sub,
                suites.isEmpty() ? List.of() : List.of(suites.split(",")), status, 2, 1, 1, 0, 50, at, "run", release, null,
                "FAILED".equals(status) ? "boom" : null, "FAILED".equals(status) ? "OTHER" : null, T1,
                List.of(new QaTestCaseResult("run", release, at, status, 50, null, null, null)));
    }

    private void seed() {
        cases.saveAll(List.of(
                testCase("c1", "k1", "Fifty% done", "wallet", "wallet.home", "REGRESSION,SMOKE", "PASSED", T1, "R1", "ROU_RW_001"),
                testCase("c2", "k2", "Under_score", "wallet", "wallet.add", "REGRESSION", "FAILED", T2, "R2", null),
                testCase("c3", "k3", "Back\\slash", "uam", "uam.login", "OTHER", "SKIPPED", T3, "R2", "ROU_RW_003")));
    }

    @Test
    void everyFilterNarrowsTheTable() {
        seed();
        assertThat(cases.search(QaTestCaseFilter.of("UI"), 0, 10).totalElements()).isEqualTo(3);
        assertThat(cases.search(f(null, "SMOKE", null, null, null, null, null), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c1");
        assertThat(cases.search(f("dev", null, null, null, null, null, null), 0, 10).totalElements()).isZero();
        assertThat(cases.search(f(null, null, "uam", null, null, null, null), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c3");
        assertThat(cases.search(f(null, null, null, null, "wallet.add", null, null), 0, 10).items()).extracting(QaTestCase::id)
                .containsExactly("c2");
        assertThat(cases.search(f(null, null, null, "SKIPPED", null, null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(cases.search(f(null, null, null, null, null, null, "R2"), 0, 10).totalElements()).isEqualTo(2);
        assertThat(cases.search(new QaTestCaseFilter("UI", null, null, null, null, null, null, null, T2, T3), 0, 10).items())
                .extracting(QaTestCase::id).containsExactly("c2");
        assertThat(cases.search(f(null, null, null, null, null, "rou_rw_003", null), 0, 10).items()).extracting(QaTestCase::id)
                .containsExactly("c3");
        assertThat(cases.search(f(null, null, null, null, null, "K2", null), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c2");
    }

    @Test
    void theTextSearchTakesLikeWildcardsLiterally() {
        seed();
        assertThat(cases.search(f(null, null, null, null, null, "fi%ty", null), 0, 10).totalElements()).isZero();
        assertThat(cases.search(f(null, null, null, null, null, "y% d", null), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c1");
        assertThat(cases.search(f(null, null, null, null, null, "r_s", null), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c2");
        assertThat(cases.search(f(null, null, null, null, null, "\\", null), 0, 10).items()).extracting(QaTestCase::id).containsExactly("c3");
        assertThat(cases.search(f(null, null, null, null, null, "x_z", null), 0, 10).totalElements()).isZero();
    }

    @Test
    void countsByStatusIgnoreTheStatusFilter() {
        seed();
        var counts = cases.counts(f(null, null, null, "FAILED", null, null, null));
        assertThat(counts.passed()).isEqualTo(1);
        assertThat(counts.failed()).isEqualTo(1);
        assertThat(counts.skipped()).isEqualTo(1);
        assertThat(cases.counts(f(null, "SMOKE", null, null, null, null, null)).total()).isEqualTo(1);
    }

    @Test
    void savingAgainReplacesTheRowAndKeepsTheHistory() {
        seed();
        QaTestCase c1 = cases.findById("c1").orElseThrow();
        QaTestCase changed = new QaTestCase(c1.id(), c1.workspace(), c1.environment(), c1.tcId(), c1.testKey(), "Renamed", c1.app(),
                c1.module(), c1.subModule(), List.of("OTHER"), "FAILED", 3, 1, 2, 0, 5, T3, "run-2", "R3", "https://r/2", "oops", "OTHER", T1,
                List.of(new QaTestCaseResult("run-2", "R3", T3, "FAILED", 5, "oops", "https://r/2", null), c1.history().get(0)));
        cases.saveAll(List.of(changed));
        QaTestCase back = cases.findById("c1").orElseThrow();
        assertThat(back.name()).isEqualTo("Renamed");
        assertThat(back.suites()).containsExactly("OTHER");
        assertThat(back.lastReportUrl()).isEqualTo("https://r/2");
        assertThat(back.history()).extracting(QaTestCaseResult::runId).containsExactly("run-2", "run");
        assertThat(back.history().get(0).startedAt()).isEqualTo(T3);
    }

    @Test
    void keysAreLookedUpPerWorkspaceAndEnvironmentAndAnEmptyListIsEmpty() {
        seed();
        assertThat(cases.findByKeys("UI", "qa", List.of("k1", "k3", "zzz"))).extracting(QaTestCase::id).containsExactlyInAnyOrder("c1", "c3");
        assertThat(cases.findByKeys("API", "qa", List.of("k1"))).isEmpty();
        assertThat(cases.findByKeys("UI", "uat", List.of("k1"))).isEmpty();
        assertThat(cases.findByKeys("UI", "qa", List.of())).isEmpty();
    }

    @Test
    void analysisFacetsAndDeleteRespectTheirLimits() {
        seed();
        assertThat(cases.findForAnalysis(QaTestCaseFilter.of("UI"), 2)).extracting(QaTestCase::id).containsExactly("c3", "c2");
        List<QaFacetRow> rows = cases.findFacetRows("UI", 10);
        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(QaFacetRow::subModule).containsExactlyInAnyOrder("wallet.home", "wallet.add", "uam.login");
        assertThat(cases.findFacetRows("UI", 1)).hasSize(1);
        assertThat(cases.findFacetRows("API", 10)).isEmpty();
        assertThat(cases.deleteById("c1")).isTrue();
        assertThat(cases.deleteById("c1")).isFalse();
    }

    private static QaTestCaseFilter f(String env, String suite, String module, String status, String sub, String q, String release) {
        return new QaTestCaseFilter("UI", env, suite, module, sub, status, q, release, null, null);
    }

    // ---- test sets ----

    private static QaTestSet set(String id, String name, Long version) {
        return new QaTestSet(id, name, "UI", "SMOKE", "@smoke", "d", "user", T1, T1, version);
    }

    @Test
    void theDatabaseRefusesAThirdSetWithAnExistingNameEvenWhenTheServiceCheckIsRaced() {
        sets.save(set("s1", "Wallet", null));
        assertThatThrownBy(() -> sets.save(set("s2", "Wallet", null))).isInstanceOf(QaConflictException.class)
                .hasMessageContaining("name already exists");
        assertThat(sets.findAll(10)).hasSize(1);
    }

    @Test
    void aStaleVersionIsAConflictAndTheStoredSetIsUntouched() {
        QaTestSet created = sets.save(set("s1", "Wallet", null));
        QaTestSet changed = sets.save(new QaTestSet("s1", "Wallet 2", "UI", "SMOKE", "@a", "", "user", T1, T2, created.version()));
        assertThat(changed.version()).isEqualTo(created.version() + 1);
        assertThatThrownBy(() -> sets.save(new QaTestSet("s1", "Stale", "UI", "SMOKE", "@a", "", "user", T1, T2, created.version())))
                .isInstanceOf(QaConflictException.class).hasMessageContaining("changed by someone else");
        assertThat(sets.findById("s1")).get().extracting(QaTestSet::name).isEqualTo("Wallet 2");
    }

    @Test
    void setsAreListedByNameWithALimitAndDeleted() {
        sets.save(set("s1", "B", null));
        sets.save(set("s2", "A", null));
        assertThat(sets.findAll(10)).extracting(QaTestSet::name).containsExactly("A", "B");
        assertThat(sets.findAll(1)).extracting(QaTestSet::name).containsExactly("A");
        assertThat(sets.findByName("B")).isPresent();
        assertThat(sets.findByName("C")).isEmpty();
        assertThat(sets.deleteById("s1")).isTrue();
        assertThat(sets.deleteById("s1")).isFalse();
    }

    // ---- endpoint inventory ----

    @Autowired
    private QaEndpointRepository endpointStore;
    @Autowired
    private QaStudioCaseRepository studio;
    @Autowired
    private QaDocumentRepository documentStore;

    private static QaEndpoint endpoint(String id, String method, String path, String module, String sub, boolean documented, long hits) {
        return new QaEndpoint(id, method, path, documented ? "P_" + id : null, documented ? 1 : null, "svc", module, sub, "READ", "text",
                documented, hits, hits * 2, hits > 0 ? T2 : null, hits > 0 ? "run-1" : null, hits > 0 ? List.of("k1", "k2") : List.of(), T1,
                documented ? T1 : null);
    }

    private void seedEndpoints() {
        jdbc.update("delete from config_qa_endpoint");
        endpointStore.saveAll(List.of(endpoint("e1", "GET", "/api/v1/a/{id}", "ACCESS", "USERS", true, 3),
                endpoint("e2", "POST", "/api/v1/a", "ACCESS", "USERS", true, 0),
                endpoint("e3", "GET", "/api/v1/b", "CONFIG", "MASTER", true, 0),
                endpoint("e4", "GET", "/api/v1/ghost_%", "undocumented", "api", false, 1)));
    }

    @Test
    void aBulkSaveOfMoreRowsThanOnePreloadChunkInsertsAndThenUpdatesEveryRow() {
        jdbc.update("delete from config_qa_endpoint");
        int rows = 1300;   // more than two preload chunks, like a sync of the whole privilege catalog
        List<QaEndpoint> first = new java.util.ArrayList<>();
        for (int i = 0; i < rows; i++) {
            first.add(endpoint("bulk-" + i, "GET", "/api/v1/bulk/" + i, "BULK", "SUB", true, 0));
        }
        endpointStore.saveAll(first);
        assertThat(endpointStore.search(QaEndpointFilter.all(), 0, 10).totalElements()).isEqualTo(rows);

        List<QaEndpoint> second = new java.util.ArrayList<>();
        for (QaEndpoint e : first) {
            second.add(e.withCatalog("RENAMED_" + e.id(), 7, "svc2", "BULK", "SUB2", "LIST", "changed", T2));
        }
        endpointStore.saveAll(second);

        assertThat(endpointStore.search(QaEndpointFilter.all(), 0, 10).totalElements()).isEqualTo(rows);
        assertThat(endpointStore.findById("bulk-0").orElseThrow().privilegeName()).isEqualTo("RENAMED_bulk-0");
        assertThat(endpointStore.findById("bulk-1299").orElseThrow().subModule()).isEqualTo("SUB2");
        assertThat(endpointStore.findById("bulk-650").orElseThrow().privilegeId()).isEqualTo(7);
    }

    @Test
    void endpointsAreStoredReadAndOrderedByModuleThenPath() {
        seedEndpoints();
        assertThat(endpointStore.findAll(10)).extracting(QaEndpoint::id).containsExactly("e2", "e1", "e3", "e4");
        assertThat(endpointStore.findAll(2)).hasSize(2);
        QaEndpoint e1 = endpointStore.findById("e1").orElseThrow();
        assertThat(e1.mappedTestKeys()).containsExactly("k1", "k2");
        assertThat(e1.hitCount()).isEqualTo(3);
        assertThat(e1.callCount()).isEqualTo(6);
        assertThat(e1.lastHitAt()).isEqualTo(T2);
        assertThat(e1.privilegeId()).isEqualTo(1);
        assertThat(endpointStore.findById("nope")).isEmpty();
        assertThat(endpointStore.findById("e4").orElseThrow().privilegeName()).isNull();
    }

    @Test
    void endpointFiltersNarrowTheTable() {
        seedEndpoints();
        assertThat(endpointStore.search(QaEndpointFilter.all(), 0, 10).totalElements()).isEqualTo(4);
        assertThat(endpointStore.search(new QaEndpointFilter("ACCESS", null, null, null, null, null), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e2", "e1");
        assertThat(endpointStore.search(new QaEndpointFilter(null, "MASTER", null, null, null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, "POST", null, null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, true, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, false, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, null, false, null), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e4");
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, null, null, "P_E3"), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e3");
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, null, null, "access"), 0, 10).totalElements()).isEqualTo(2);
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, null, null, "_%"), 0, 10).items())
                .extracting(QaEndpoint::id).containsExactly("e4");
        assertThat(endpointStore.search(new QaEndpointFilter(null, null, null, null, null, "x_y"), 0, 10).totalElements()).isZero();
        assertThat(endpointStore.search(QaEndpointFilter.all(), 1, 3).items()).hasSize(1);
    }

    @Test
    void endpointsAreReplacedByIdAndDeletedInBatches() {
        seedEndpoints();
        QaEndpoint e3 = endpointStore.findById("e3").orElseThrow();
        endpointStore.saveAll(List.of(e3.withHits(2, 5, T3, "run-9", List.of("k9"))));
        QaEndpoint changed = endpointStore.findById("e3").orElseThrow();
        assertThat(changed.hitCount()).isEqualTo(2);
        assertThat(changed.mappedTestKeys()).containsExactly("k9");
        endpointStore.deleteAllById(List.of("e1", "e2", "missing"));
        assertThat(endpointStore.findAll(10)).extracting(QaEndpoint::id).containsExactly("e3", "e4");
        endpointStore.deleteAllById(List.of());
        assertThat(endpointStore.findAll(10)).hasSize(2);
    }

    @Test
    void theMethodAndPathAreUniqueInTheDatabase() {
        seedEndpoints();
        assertThatThrownBy(() -> endpointStore.saveAll(List.of(endpoint("dup", "GET", "/api/v1/b", "CONFIG", "MASTER", true, 0))))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void moreThanAThousandRowsAreReadWhenTheCapAllowsIt() {
        jdbc.update("delete from config_qa_endpoint");
        List<QaEndpoint> many = new java.util.ArrayList<>();
        List<QaTestCase> manyCases = new java.util.ArrayList<>();
        for (int i = 0; i < 1100; i++) {
            many.add(endpoint("x" + i, "GET", "/api/v1/many/" + i, "MOD", "SUB", true, 0));
            manyCases.add(testCase("t" + i, "key-" + i, "name " + i, "wallet", "wallet.home", "REGRESSION", "PASSED", T1, "R1", null));
        }
        endpointStore.saveAll(many);
        cases.saveAll(manyCases);
        assertThat(endpointStore.findAll(10_000)).hasSize(1100);
        assertThat(endpointStore.search(QaEndpointFilter.all(), 0, 5000).items()).hasSize(1100);
        assertThat(cases.findForAnalysis(QaTestCaseFilter.of("UI"), 5000)).hasSize(1100);
        assertThat(cases.search(QaTestCaseFilter.of("UI"), 0, 5000).items()).hasSize(1100);
        assertThat(cases.findFacetRows("UI", 5000)).hasSize(1100);
        assertThat(cases.findByKeysInWorkspace("UI", List.of("key-1", "key-2", "nope"))).hasSize(2);
        assertThat(cases.findByKeysInWorkspace("UI", List.of())).isEmpty();
        assertThat(cases.findByKeysInWorkspace("API", List.of("key-1"))).isEmpty();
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
        documentStore.save(new QaDocument("test-plan", "Plan", "# plan", T1));
        documentStore.save(new QaDocument("api-wallet", "Wallet API", "# wallet", T2, "API", "wallet"));
        documentStore.save(new QaDocument("api-uam", "UAM API", "# uam", T3, "API", "uam"));
        QaDocument api = documentStore.findByName("api-wallet").orElseThrow();
        assertThat(api.category()).isEqualTo("API");
        assertThat(api.module()).isEqualTo("wallet");
        assertThat(documentStore.findByName("test-plan").orElseThrow().category()).isEqualTo("QA");
        assertThat(documentStore.findByName("test-plan").orElseThrow().module()).isNull();
        assertThat(documentStore.findInfos(null, 10)).extracting(QaDocumentInfo::name).containsExactly("api-uam", "api-wallet", "test-plan");
        assertThat(documentStore.findInfos("API", 10)).extracting(QaDocumentInfo::name).containsExactly("api-uam", "api-wallet");
        assertThat(documentStore.findInfos("API", 10).get(0).module()).isEqualTo("uam");
        assertThat(documentStore.findInfos("API", 10).get(0).sizeBytes()).isEqualTo(5);
        assertThat(documentStore.findInfos("QA", 10)).extracting(QaDocumentInfo::name).containsExactly("test-plan");
        assertThat(documentStore.findInfos("API", 1)).hasSize(1);
        assertThat(documentStore.deleteByName("api-wallet")).isTrue();
        assertThat(documentStore.deleteByName("api-wallet")).isFalse();
        assertThat(documentStore.findByName("api-wallet")).isEmpty();
        assertThat(documentStore.findInfos("API", 10)).extracting(QaDocumentInfo::name).containsExactly("api-uam");
    }

    @Test
    void aReplacedDocumentChangesItsCategoryAndModule() {
        documentStore.save(new QaDocument("notes", "Notes", "a", T1));
        documentStore.save(new QaDocument("notes", "Notes", "b", T2, "API", "notes"));
        assertThat(documentStore.findByName("notes").orElseThrow().category()).isEqualTo("API");
        assertThat(documentStore.findInfos("QA", 10)).isEmpty();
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
}
