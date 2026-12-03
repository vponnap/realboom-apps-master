package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaEndpointModels.Detail;
import com.railcab.config.qa.application.QaEndpointModels.EndpointPage;
import com.railcab.config.qa.application.QaEndpointModels.SyncResult;
import com.railcab.config.qa.application.QaEndpointQuery;
import com.railcab.config.qa.application.QaEndpointService;
import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.domain.QaCatalogEntry;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentRepository;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaEndpointHit;
import com.railcab.config.qa.domain.QaEndpointNotFoundException;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/** Syncing the catalog, recording calls from runs, and reading the inventory, with in-memory ports. */
class QaEndpointServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-26T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-10-20T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-21T08:00:00Z");

    private final QaFakes.Endpoints store = new QaFakes.Endpoints();
    private final QaFakes.TestCases testCases = new QaFakes.TestCases();
    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final MutableClock clock = new MutableClock(NOW);
    private final QaEndpointService inventory = new QaEndpointService(store, testCases, clock);
    private final QaService recorder = new QaService(runs, new NoDocuments(), testCases, new QaReleaseAllocator(runs), inventory, clock);

    private static QaCatalogEntry entry(int id, String name, String path, String operation, String module, String sub) {
        return new QaCatalogEntry(id, name, null, path, "rider-uam", module, sub, operation, "Allows " + name);
    }

    private List<QaCatalogEntry> catalog() {
        return List.of(entry(1, "USER_LIST", "/api/v1/uam/users", "LIST", "ACCESS", "USERS"),
                entry(2, "USER_READ", "/api/v1/uam/users/{userId}", "READ", "ACCESS", "USERS"),
                entry(3, "USER_UPDATE", "/api/v1/uam/users/{userId}", "UPDATE", "ACCESS", "USERS"),
                entry(4, "ROLE_LIST", "/api/v1/uam/roles", "LIST", "ACCESS", "ROLES"),
                entry(5, "CITY_LIST", "/api/v1/config/cities", "LIST", "CONFIGURATION", "MASTER"));
    }

    private static QaEndpointHit hit(String method, String path, int count) {
        return new QaEndpointHit(method, path, count, List.of(200));
    }

    private QaRunCommand run(int build, Instant at, ScenarioCommand... scenarios) {
        return new QaRunCommand("qa", "@regression", "job", build, null, at, 1L, null, "QA_REG_OCT20_R1", "REGRESSION", "API", null, null,
                null, List.of(scenarios));
    }

    private static ScenarioCommand scenario(String name, String status, QaEndpointHit... hits) {
        return new ScenarioCommand("users.feature", name, List.of("@uam", "@regression"), null, status, 5L, null, null, null, null, null,
                null, List.of(hits), null);
    }

    // ---- sync ----

    @Test
    void aFirstSyncCreatesOneRowPerMethod() {
        SyncResult result = inventory.sync("privilege.json", catalog());
        assertThat(result.received()).isEqualTo(6);
        assertThat(result.created()).isEqualTo(6);
        assertThat(result.updated()).isZero();
        assertThat(result.retired()).isZero();
        assertThat(result.syncedAt()).isEqualTo(NOW);
        assertThat(store.store.values()).extracting(QaEndpoint::key).containsExactlyInAnyOrder("GET /api/v1/uam/users",
                "GET /api/v1/uam/users/{userId}", "PUT /api/v1/uam/users/{userId}", "PATCH /api/v1/uam/users/{userId}",
                "GET /api/v1/uam/roles", "GET /api/v1/config/cities");
        QaEndpoint row = store.store.values().stream().filter(e -> e.key().equals("GET /api/v1/uam/users")).findFirst().orElseThrow();
        assertThat(row.privilegeName()).isEqualTo("USER_LIST");
        assertThat(row.privilegeId()).isEqualTo(1);
        assertThat(row.module()).isEqualTo("ACCESS");
        assertThat(row.subModule()).isEqualTo("USERS");
        assertThat(row.documented()).isTrue();
        assertThat(row.hitCount()).isZero();
        assertThat(row.syncedAt()).isEqualTo(NOW);
        assertThat(row.firstSeenAt()).isEqualTo(NOW);
    }

    @Test
    void syncingAgainChangesNothingButTheCatalogFieldsAndKeepsTheHistory() {
        inventory.sync("s", catalog());
        recorder.record(run(1, T1, scenario("lists users", "PASSED", hit("GET", "/api/v1/uam/users", 4))));
        clock.advance(java.time.Duration.ofHours(1));
        List<QaCatalogEntry> renamed = new ArrayList<>(catalog());
        renamed.set(0, entry(1, "USER_LIST_V2", "/api/v1/uam/users", "LIST", "ACCESS", "USERS"));
        SyncResult again = inventory.sync("s", renamed);
        assertThat(again.created()).isZero();
        assertThat(again.updated()).isEqualTo(6);
        assertThat(store.store).hasSize(6);
        QaEndpoint users = store.store.values().stream().filter(e -> e.key().equals("GET /api/v1/uam/users")).findFirst().orElseThrow();
        assertThat(users.privilegeName()).isEqualTo("USER_LIST_V2");
        assertThat(users.hitCount()).isEqualTo(1);
        assertThat(users.callCount()).isEqualTo(4);
        assertThat(users.syncedAt()).isEqualTo(NOW.plus(java.time.Duration.ofHours(1)));
        assertThat(users.firstSeenAt()).isEqualTo(NOW);
    }

    @Test
    void anEntryThatLeavesTheCatalogBecomesUndocumentedAndIsNeverDeleted() {
        inventory.sync("s", catalog());
        recorder.record(run(1, T1, scenario("lists roles", "PASSED", hit("GET", "/api/v1/uam/roles", 1))));
        SyncResult result = inventory.sync("s", catalog().subList(0, 3));
        assertThat(result.retired()).isEqualTo(2);
        assertThat(store.store).hasSize(6);
        QaEndpoint roles = store.store.values().stream().filter(e -> e.key().equals("GET /api/v1/uam/roles")).findFirst().orElseThrow();
        assertThat(roles.documented()).isFalse();
        assertThat(roles.hitCount()).isEqualTo(1);
        inventory.sync("s", catalog());
        assertThat(store.store.values().stream().filter(e -> e.key().equals("GET /api/v1/uam/roles")).findFirst().orElseThrow().documented())
                .isTrue();
    }

    @Test
    void explicitMethodsAreUsedAndTheFirstOfTwoIdenticalEntriesWins() {
        QaCatalogEntry explicit = new QaCatalogEntry(9, "X_MANAGE", List.of("post", "DELETE"), "/api/v1/x", "svc", null, null, "MANAGE", null);
        QaCatalogEntry duplicate = new QaCatalogEntry(10, "X_OTHER", List.of("POST"), "/api/v1/x", "svc", "M", "S", "CREATE", null);
        SyncResult result = inventory.sync("s", List.of(explicit, duplicate));
        assertThat(result.received()).isEqualTo(2);
        assertThat(store.store.values()).extracting(QaEndpoint::key).containsExactlyInAnyOrder("POST /api/v1/x", "DELETE /api/v1/x");
        QaEndpoint post = store.store.values().stream().filter(e -> e.method().equals("POST")).findFirst().orElseThrow();
        assertThat(post.privilegeName()).isEqualTo("X_MANAGE");
        assertThat(post.module()).isEqualTo("undocumented");
        assertThat(post.subModule()).isEqualTo("unknown");
    }

    @Test
    void anInvalidCatalogChangesNothing() {
        assertThatThrownBy(() -> inventory.sync("s", List.of(entry(1, "N", "no-slash", "READ", "M", "S"))))
                .isInstanceOf(QaValidationException.class);
        assertThat(store.store).isEmpty();
    }

    @Test
    void anUndocumentedRowThatTheCatalogNowCoversIsMergedIntoTheCatalogRow() {
        recorder.record(run(1, T1, scenario("reads a foo", "PASSED", hit("GET", "/api/v1/foo/17", 3))));
        assertThat(store.store.values()).singleElement().satisfies(e -> {
            assertThat(e.documented()).isFalse();
            assertThat(e.path()).isEqualTo("/api/v1/foo/{id}");
        });
        recorder.record(run(2, T2, scenario("reads another foo", "PASSED", hit("GET", "/api/v1/foo/18", 1))));
        SyncResult result = inventory.sync("s", List.of(entry(7, "FOO_READ", "/api/v1/foo/{fooId}", "READ", "FOO", "BAR")));
        assertThat(result.merged()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(store.store.values()).singleElement().satisfies(e -> {
            assertThat(e.documented()).isTrue();
            assertThat(e.path()).isEqualTo("/api/v1/foo/{fooId}");
            assertThat(e.hitCount()).isEqualTo(2);
            assertThat(e.callCount()).isEqualTo(4);
            assertThat(e.mappedTestKeys()).hasSize(2);
            assertThat(e.lastHitAt()).isEqualTo(T2);
        });
    }

    @Test
    void anUndocumentedRowWithTheSameKeyAsANewCatalogEntryBecomesThatEntry() {
        recorder.record(run(1, T1, scenario("reads a foo", "PASSED", hit("GET", "/api/v1/foo/{id}", 2))));
        SyncResult result = inventory.sync("s", List.of(entry(7, "FOO_READ", "/api/v1/foo/{id}", "READ", "FOO", "BAR")));
        assertThat(result.created()).isZero();
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.merged()).isZero();
        assertThat(store.store.values()).singleElement().satisfies(e -> {
            assertThat(e.documented()).isTrue();
            assertThat(e.hitCount()).isEqualTo(1);
            assertThat(e.module()).isEqualTo("FOO");
        });
    }

    // ---- recording calls ----

    @Test
    void aRunsCallsAreMatchedToTheCatalogAndCounted() {
        inventory.sync("s", catalog());
        recorder.record(run(1, T1,
                scenario("lists users", "PASSED", hit("GET", "/api/v1/uam/users", 2), hit("GET", "/api/v1/uam/users/42", 1)),
                scenario("reads a user", "PASSED", hit("GET", "/api/v1/uam/users/7", 1)),
                scenario("no calls", "PASSED")));
        QaEndpoint list = find("GET /api/v1/uam/users");
        QaEndpoint read = find("GET /api/v1/uam/users/{userId}");
        assertThat(list.hitCount()).isEqualTo(1);
        assertThat(list.callCount()).isEqualTo(2);
        assertThat(read.hitCount()).isEqualTo(2);
        assertThat(read.callCount()).isEqualTo(2);
        assertThat(read.mappedTestKeys()).containsExactly("uam:users:lists-users", "uam:users:reads-a-user");
        assertThat(read.lastHitAt()).isEqualTo(T1);
        assertThat(find("PUT /api/v1/uam/users/{userId}").hitCount()).isZero();
        assertThat(store.store).hasSize(6);
    }

    @Test
    void aCallToAnEndpointNotInTheCatalogIsKeptAsUndocumented() {
        inventory.sync("s", catalog());
        recorder.record(run(1, T1, scenario("odd", "PASSED", hit("POST", "/api/v1/uam/users/42/lock", 1))));
        QaEndpoint odd = find("POST /api/v1/uam/users/{id}/lock");
        assertThat(odd.documented()).isFalse();
        assertThat(odd.hitCount()).isEqualTo(1);
        assertThat(store.store).hasSize(7);
    }

    @Test
    void aReplacedUploadDoesNotCountAgain() {
        inventory.sync("s", catalog());
        recorder.record(run(1, T1, scenario("lists users", "PASSED", hit("GET", "/api/v1/uam/users", 2))));
        recorder.record(run(1, T1, scenario("lists users", "PASSED", hit("GET", "/api/v1/uam/users", 2))));
        QaEndpoint list = find("GET /api/v1/uam/users");
        assertThat(list.hitCount()).isEqualTo(1);
        assertThat(list.callCount()).isEqualTo(2);
        recorder.record(run(2, T2, scenario("lists users", "PASSED", hit("GET", "/api/v1/uam/users", 5))));
        assertThat(find("GET /api/v1/uam/users").hitCount()).isEqualTo(2);
        assertThat(find("GET /api/v1/uam/users").callCount()).isEqualTo(7);
    }

    @Test
    void runsWithoutCallsLeaveTheInventoryAlone() {
        recorder.record(run(1, T1, scenario("a", "PASSED")));
        assertThat(store.store).isEmpty();
        inventory.recordHits("run", T1, List.of());
        assertThat(store.store).isEmpty();
    }

    private QaEndpoint find(String key) {
        return store.store.values().stream().filter(e -> e.key().equals(key)).findFirst().orElseThrow();
    }

    // ---- reading ----

    private void seed() {
        inventory.sync("s", catalog());
        recorder.record(run(1, T1,
                scenario("lists users", "PASSED", hit("GET", "/api/v1/uam/users", 2)),
                scenario("reads a user", "FAILED", hit("GET", "/api/v1/uam/users/7", 1), hit("POST", "/api/v1/ghost", 1))));
    }

    @Test
    void coverageCountsOnlyDocumentedEndpoints() {
        seed();
        var c = inventory.search(QaEndpointFilter.all(), 0, 50).coverage();
        assertThat(c.documented()).isEqualTo(6);
        assertThat(c.tested()).isEqualTo(2);
        assertThat(c.untested()).isEqualTo(4);
        assertThat(c.coveragePct()).isEqualTo(33.3);
        assertThat(c.undocumentedTested()).isEqualTo(1);
        assertThat(c.totalEndpoints()).isEqualTo(7);
        assertThat(c.modulesCovered()).isEqualTo(1);
        assertThat(c.subModulesCovered()).isEqualTo(1);
        assertThat(c.mappedScenarios()).isEqualTo(2);
        assertThat(c.lastSyncedAt()).isEqualTo(NOW);
    }

    @Test
    void anEmptyInventoryHasZeroCoverage() {
        EndpointPage page = inventory.search(QaEndpointFilter.all(), 0, 50);
        assertThat(page.coverage().documented()).isZero();
        assertThat(page.coverage().coveragePct()).isZero();
        assertThat(page.coverage().lastSyncedAt()).isNull();
        assertThat(page.items()).isEmpty();
        assertThat(page.totalPages()).isZero();
    }

    @Test
    void theTablePagesFiltersAndIsOrderedByModuleThenPath() {
        seed();
        EndpointPage page = inventory.search(QaEndpointFilter.all(), 0, 3);
        assertThat(page.items()).hasSize(3);
        assertThat(page.totalElements()).isEqualTo(7);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.size()).isEqualTo(3);
        assertThat(page.items().get(0).module()).isEqualTo("ACCESS");
        assertThat(inventory.search(QaEndpointFilter.all(), 2, 3).items()).hasSize(1);
        assertThat(inventory.search(QaEndpointFilter.all(), -2, 0).size()).isEqualTo(1);
        assertThat(inventory.search(QaEndpointFilter.all(), 0, 500).size()).isEqualTo(50);
        assertThat(inventory.search(QaEndpointQuery.of("ACCESS", null, null, null, null, null), 0, 50).totalElements()).isEqualTo(5);
        assertThat(inventory.search(QaEndpointQuery.of(null, "ROLES", null, null, null, null), 0, 50).totalElements()).isEqualTo(1);
        assertThat(inventory.search(QaEndpointQuery.of(null, null, "put", null, null, null), 0, 50).totalElements()).isEqualTo(1);
        assertThat(inventory.search(QaEndpointQuery.of(null, null, null, "true", null, null), 0, 50).totalElements()).isEqualTo(3);
        assertThat(inventory.search(QaEndpointQuery.of(null, null, null, "false", "true", null), 0, 50).totalElements()).isEqualTo(4);
        assertThat(inventory.search(QaEndpointQuery.of(null, null, null, null, "false", null), 0, 50).items())
                .extracting(i -> i.path()).containsExactly("/api/v1/ghost");
        assertThat(inventory.search(QaEndpointQuery.of(null, null, null, null, null, "role_list"), 0, 50).items())
                .extracting(i -> i.privilegeName()).containsExactly("ROLE_LIST");
        assertThat(inventory.search(QaEndpointQuery.of(null, null, null, null, null, "cities"), 0, 50).totalElements()).isEqualTo(1);
    }

    @Test
    void aRowShowsItsHitsAndHowManyTestsMapToIt() {
        seed();
        var item = inventory.search(QaEndpointQuery.of(null, null, "GET", null, null, "{userId}"), 0, 50).items().get(0);
        assertThat(item.hitCount()).isEqualTo(1);
        assertThat(item.callCount()).isEqualTo(1);
        assertThat(item.mappedCount()).isEqualTo(1);
        assertThat(item.mappedTestKeys()).containsExactly("uam:users:reads-a-user");
        assertThat(item.lastHitAt()).isEqualTo(T1);
    }

    @Test
    void queryRefusesBadMethodFlagsAndTooLongText() {
        assertThatThrownBy(() -> QaEndpointQuery.of(null, null, "FETCH", "maybe", "perhaps", "q".repeat(101)))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).hasSize(4));
        QaEndpointFilter blank = QaEndpointQuery.of(" ", " ", " ", " ", " ", " ");
        assertThat(blank).isEqualTo(QaEndpointFilter.all());
        assertThat(QaEndpointQuery.of(null, null, null, "TRUE", "False", null).tested()).isTrue();
    }

    @Test
    void exportReturnsTheFilteredRows() {
        seed();
        assertThat(inventory.exportRows(QaEndpointFilter.all())).hasSize(7);
        assertThat(inventory.exportRows(QaEndpointQuery.of(null, null, null, "true", null, null))).hasSize(3);
    }

    @Test
    void oneEndpointShowsTheTestsThatCalledIt() {
        seed();
        String id = find("GET /api/v1/uam/users/{userId}").id();
        testCases.saveAll(List.of(testCase("a", "API", "qa", "uam:users:reads-a-user", "Reads a user", "FAILED", T1),
                testCase("b", "API", "uat", "uam:users:reads-a-user", "Reads a user", "PASSED", T2),
                testCase("c", "UI", "qa", "uam:users:reads-a-user", "Same key in the UI workspace", "PASSED", T2)));
        Detail detail = inventory.get(id);
        assertThat(detail.path()).isEqualTo("/api/v1/uam/users/{userId}");
        assertThat(detail.description()).isEqualTo("Allows USER_READ");
        assertThat(detail.operation()).isEqualTo("READ");
        assertThat(detail.mappedCount()).isEqualTo(1);
        assertThat(detail.tests()).singleElement().satisfies(t -> {
            assertThat(t.id()).isEqualTo("b");
            assertThat(t.status()).isEqualTo("PASSED");
            assertThat(t.lastRunAt()).isEqualTo(T2);
            assertThat(t.name()).isEqualTo("Reads a user");
        });
    }

    @Test
    void aTestCaseThatWasForgottenIsLeftOutOfTheList() {
        seed();
        assertThat(inventory.get(find("GET /api/v1/uam/users").id()).tests()).hasSize(1);
        testCases.store.clear();
        assertThat(inventory.get(find("GET /api/v1/uam/users").id()).tests()).isEmpty();
        assertThat(inventory.get(find("GET /api/v1/uam/roles").id()).tests()).isEmpty();
    }

    @Test
    void anUnknownEndpointIsNotFound() {
        assertThatThrownBy(() -> inventory.get("nope")).isInstanceOf(QaEndpointNotFoundException.class).hasMessage("QA endpoint not found");
    }

    @Test
    void filtersListModulesSubModulesAndMethodsInUse() {
        seed();
        var f = inventory.filters();
        assertThat(f.modules()).extracting(m -> m.module()).containsExactly("ACCESS", "CONFIGURATION", "undocumented");
        assertThat(f.modules().get(0).subModules()).containsExactly("ROLES", "USERS");
        assertThat(f.methods()).containsExactly("GET", "POST", "PUT", "PATCH");
        assertThat(new QaEndpointService(new QaFakes.Endpoints(), testCases, clock).filters().modules()).isEmpty();
    }

    private static com.railcab.config.qa.domain.QaTestCase testCase(String id, String workspace, String env, String key, String name,
                                                                    String status, Instant at) {
        return new com.railcab.config.qa.domain.QaTestCase(id, workspace, env, null, key, name, null, "uam", "users", List.of("OTHER"),
                status, 1, 1, 0, 0, 5, at, "run", "R", null, null, null, T1, List.of());
    }

    private static final class NoDocuments implements QaDocumentRepository {
        @Override
        public void save(QaDocument document) {
        }

        @Override
        public java.util.Optional<QaDocument> findByName(String name) {
            return java.util.Optional.empty();
        }

        @Override

        public boolean deleteByName(String name) {

            return false;

        }


        @Override
        public List<QaDocumentInfo> findInfos(String category, int limit) {
            return List.of();
        }
    }
}
