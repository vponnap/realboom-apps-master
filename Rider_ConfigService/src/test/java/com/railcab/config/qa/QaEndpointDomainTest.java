package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.qa.domain.QaCatalogEntry;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointAggregator;
import com.railcab.config.qa.domain.QaEndpointAggregator.ScenarioHits;
import com.railcab.config.qa.domain.QaEndpointHit;
import com.railcab.config.qa.domain.QaEndpointMatcher;
import com.railcab.config.qa.domain.QaEndpointMethods;
import com.railcab.config.qa.domain.QaEndpointPaths;
import com.railcab.config.qa.domain.QaEndpointSyncValidator;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;
import com.railcab.config.qa.domain.QaRunValidator;
import com.railcab.config.qa.domain.QaValidationException;

/** The pure parts of the endpoint inventory: path normalising, method rules, matching, hit folding and validation. */
class QaEndpointDomainTest {

    private static final Instant T1 = Instant.parse("2026-10-20T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-21T08:00:00Z");

    private final AtomicInteger counter = new AtomicInteger();

    // ---- path normalising ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "/api/v1/users/42?x=1|/api/v1/users/{id}",
            "/api/v1/users/550e8400-e29b-41d4-a716-446655440000/roles/|/api/v1/users/{id}/roles",
            "/api/v1/orders/507f1f77bcf86cd799439011|/api/v1/orders/{id}",
            "//a///b|/a/b",
            "/a/{runId}/b#top|/a/{id}/b",
            "/api/v1/oauth2/token|/api/v1/oauth2/token",
            "/api/v1/things/abc123|/api/v1/things/abc123",
            "/api/v1/things/a1b2c3d4e5f6g7h8i9j0k1l2|/api/v1/things/{id}",
            "/api/v1/things/01ARZ3NDEKTSV4RRFFQ69G5FAV|/api/v1/things/{id}",
            "/api/v1/internal-service-token-endpoint-name/x|/api/v1/internal-service-token-endpoint-name/x",
            "  /health  |/health"})
    void aPathIsNormalised(String path, String expected) {
        assertThat(QaEndpointPaths.normalize(path)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?x=1", "#a", "/"})
    void anEmptyPathIsTheRoot(String path) {
        assertThat(QaEndpointPaths.normalize(path)).isEqualTo("/");
    }

    @Test
    void aNullPathIsTheRootAndNormalisingTwiceChangesNothing() {
        assertThat(QaEndpointPaths.normalize(null)).isEqualTo("/");
        String once = QaEndpointPaths.normalize("/api/v1/users/42/roles/7?x=1");
        assertThat(QaEndpointPaths.normalize(once)).isEqualTo(once);
        assertThat(QaEndpointPaths.segments("/a//b/")).containsExactly("a", "b");
        assertThat(QaEndpointPaths.isId("{anything}")).isTrue();
        assertThat(QaEndpointPaths.isId("users")).isFalse();
    }

    // ---- methods by operation ----

    @Test
    void anOperationStandsForItsMethods() {
        assertThat(QaEndpointMethods.forOperation("CREATE")).containsExactly("POST");
        assertThat(QaEndpointMethods.forOperation("READ")).containsExactly("GET");
        assertThat(QaEndpointMethods.forOperation("LIST")).containsExactly("GET");
        assertThat(QaEndpointMethods.forOperation("UPDATE")).containsExactly("PUT", "PATCH");
        assertThat(QaEndpointMethods.forOperation("DELETE")).containsExactly("DELETE");
        assertThat(QaEndpointMethods.forOperation("MANAGE")).containsExactly("GET", "POST", "PUT", "PATCH", "DELETE");
        assertThat(QaEndpointMethods.forOperation("WHATEVER")).isEmpty();
        assertThat(QaEndpointMethods.forOperation(null)).isEmpty();
    }

    @Test
    void aCatalogEntryUsesItsListedMethodsElseThoseOfItsOperation() {
        assertThat(new QaCatalogEntry(1, "N", List.of("post", "POST", "get"), "/a", null, "m", "s", "READ", null).methods())
                .containsExactly("POST", "GET");
        assertThat(new QaCatalogEntry(1, "N", null, "/a", null, "m", "s", "UPDATE", null).methods()).containsExactly("PUT", "PATCH");
        assertThat(new QaCatalogEntry(1, "N", List.of(), "/a", null, "m", "s", "LIST", null).methods()).containsExactly("GET");
    }

    // ---- matching ----

    private QaEndpoint row(String method, String path, boolean documented) {
        return new QaEndpoint("id-" + counter.incrementAndGet(), method, path, "P_" + counter.get(), counter.get(), "svc", "mod", "sub",
                "READ", "d", documented, 0, 0, null, null, List.of(), T1, documented ? T1 : null);
    }

    private QaEndpointMatcher matcher() {
        return new QaEndpointMatcher(List.of(row("GET", "/api/v1/users/**", true), row("GET", "/api/v1/users/{userId}", true),
                row("GET", "/api/v1/users/me", true), row("POST", "/api/v1/users", true), row("GET", "/api/v1/orders/{id}/items", true),
                row("GET", "/api/v1/ghost", false), row("DELETE", "/api/v1/users/{id}", true)));
    }

    @Test
    void aFixedSegmentBeatsAPlaceholderAndAPlaceholderBeatsTheRest() {
        QaEndpointMatcher m = matcher();
        assertThat(m.find("GET", "/api/v1/users/me")).get().extracting(QaEndpoint::path).isEqualTo("/api/v1/users/me");
        assertThat(m.find("GET", "/api/v1/users/{id}")).get().extracting(QaEndpoint::path).isEqualTo("/api/v1/users/{userId}");
        assertThat(m.find("GET", "/api/v1/users/{id}/roles/{id}")).get().extracting(QaEndpoint::path).isEqualTo("/api/v1/users/**");
    }

    @Test
    void aWildcardThatCoversTheWholeApiIsNeverUsedToMatchACall() {
        // The real catalog has legacy entries such as GET /api/v1/** and POST /api: they must not claim calls that have no entry.
        QaEndpointMatcher m = new QaEndpointMatcher(List.of(row("GET", "/api/v1/**", true), row("GET", "/api/**", true),
                row("GET", "/api/v1/users/**", true)));
        assertThat(m.find("GET", "/api/v1/zzz/undocumented-thing")).isEmpty();
        assertThat(m.find("GET", "/api/v1/users/{id}")).get().extracting(QaEndpoint::path).isEqualTo("/api/v1/users/**");
    }

    @Test
    void theRestWildcardAlsoMatchesNothingAfterThePrefix() {
        assertThat(matcher().find("GET", "/api/v1/users")).get().extracting(QaEndpoint::path).isEqualTo("/api/v1/users/**");
    }

    @Test
    void theMethodMustMatch() {
        QaEndpointMatcher m = matcher();
        assertThat(m.find("POST", "/api/v1/users")).get().extracting(QaEndpoint::method).isEqualTo("POST");
        assertThat(m.find("POST", "/api/v1/users/{id}")).isEmpty();
        assertThat(m.find("PUT", "/api/v1/users/{id}")).isEmpty();
        assertThat(m.find("DELETE", "/api/v1/users/{id}")).isPresent();
    }

    @Test
    void aPlaceholderIsExactlyOneSegment() {
        QaEndpointMatcher m = matcher();
        assertThat(m.find("GET", "/api/v1/orders/{id}/items")).isPresent();
        assertThat(m.find("GET", "/api/v1/orders/{id}")).isEmpty();
        assertThat(m.find("GET", "/api/v1/orders/{id}/items/{id}")).isEmpty();
        assertThat(m.find("GET", "/api/v1/orders/items")).isEmpty();
    }

    @Test
    void undocumentedRowsAreNotUsedForMatching() {
        assertThat(matcher().find("GET", "/api/v1/ghost")).isEmpty();
        assertThat(matcher().find("GET", "/nothing/here")).isEmpty();
        assertThat(new QaEndpointMatcher(List.of()).find("GET", "/a")).isEmpty();
    }

    @Test
    void aFixedLiteralInTheCallDoesNotMatchAPlaceholderOfAnotherLength() {
        QaEndpointMatcher m = new QaEndpointMatcher(List.of(row("GET", "/a/{x}/c", true)));
        assertThat(m.find("GET", "/a/b/c")).isPresent();
        assertThat(m.find("GET", "/a/b/d")).isEmpty();
        assertThat(m.find("GET", "/a/b")).isEmpty();
    }

    // ---- the row ----

    @Test
    void hitsAddUpAndTheNewestRunWins() {
        QaEndpoint base = row("GET", "/a", true);
        QaEndpoint first = base.withHits(2, 5, T2, "run-2", List.of("k1", "k2"));
        assertThat(first.hitCount()).isEqualTo(2);
        assertThat(first.callCount()).isEqualTo(5);
        assertThat(first.lastHitAt()).isEqualTo(T2);
        assertThat(first.lastHitRunId()).isEqualTo("run-2");
        assertThat(first.tested()).isTrue();
        QaEndpoint older = first.withHits(1, 1, T1, "run-1", List.of("k3", "k1"));
        assertThat(older.hitCount()).isEqualTo(3);
        assertThat(older.lastHitAt()).isEqualTo(T2);
        assertThat(older.lastHitRunId()).isEqualTo("run-2");
        assertThat(older.mappedTestKeys()).containsExactly("k3", "k1", "k2");
        assertThat(base.tested()).isFalse();
    }

    @Test
    void onlyTheNewestFiftyTestKeysAreKept() {
        QaEndpoint row = row("GET", "/a", true);
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            keys.add("k" + i);
        }
        QaEndpoint kept = row.withHits(60, 60, T1, "r", keys);
        assertThat(kept.mappedTestKeys()).hasSize(50);
        assertThat(kept.mappedTestKeys().get(0)).isEqualTo("k0");
        assertThat(kept.withHits(1, 1, T2, "r2", List.of("new")).mappedTestKeys()).hasSize(50).first().isEqualTo("new");
    }

    @Test
    void aRetiredRowKeepsItsHistory() {
        QaEndpoint hit = row("GET", "/a", true).withHits(3, 4, T1, "r", List.of("k"));
        QaEndpoint retired = hit.retired();
        assertThat(retired.documented()).isFalse();
        assertThat(retired.hitCount()).isEqualTo(3);
        assertThat(retired.mappedTestKeys()).containsExactly("k");
        assertThat(retired.syncedAt()).isEqualTo(hit.syncedAt());
    }

    @Test
    void catalogFieldsAreReplacedButTheHistoryStays() {
        QaEndpoint hit = row("GET", "/a", true).withHits(3, 4, T1, "r", List.of("k"));
        QaEndpoint synced = hit.withCatalog("NEW_NAME", 9, "svc2", "mod2", "sub2", "LIST", "text", T2);
        assertThat(synced.privilegeName()).isEqualTo("NEW_NAME");
        assertThat(synced.privilegeId()).isEqualTo(9);
        assertThat(synced.module()).isEqualTo("mod2");
        assertThat(synced.documented()).isTrue();
        assertThat(synced.syncedAt()).isEqualTo(T2);
        assertThat(synced.hitCount()).isEqualTo(3);
        assertThat(synced.key()).isEqualTo("GET /a");
    }

    @Test
    void mergingAnUndocumentedRowAddsItsHistoryAndAnUnhitRowChangesNothing() {
        QaEndpoint target = row("GET", "/a/{x}", true).withHits(1, 1, T1, "r1", List.of("k1"));
        QaEndpoint other = row("GET", "/a/{id}", false).withHits(2, 6, T2, "r2", List.of("k2"));
        QaEndpoint merged = target.mergedWith(other);
        assertThat(merged.hitCount()).isEqualTo(3);
        assertThat(merged.callCount()).isEqualTo(7);
        assertThat(merged.lastHitRunId()).isEqualTo("r2");
        assertThat(merged.mappedTestKeys()).containsExactly("k2", "k1");
        assertThat(target.mergedWith(row("GET", "/a/{id}", false))).isSameAs(target);
    }

    // ---- folding hits ----

    private List<QaEndpoint> apply(List<ScenarioHits> scenarios, List<QaEndpoint> existing, Instant at, String runId) {
        return QaEndpointAggregator.apply(runId, at, scenarios, existing, () -> "new-" + counter.incrementAndGet(), T2);
    }

    private static QaEndpointHit hit(String method, String path, Integer count) {
        return new QaEndpointHit(method, path, count, List.of(200));
    }

    @Test
    void callsAreCountedPerScenarioAndPerCall() {
        QaEndpoint users = row("GET", "/api/v1/users/{id}", true);
        List<QaEndpoint> changed = apply(List.of(
                new ScenarioHits("t1", List.of(hit("get", "/api/v1/users/42", 3), hit("GET", "/api/v1/users/7", 2))),
                new ScenarioHits("t2", List.of(hit("GET", "/api/v1/users/9", null)))), List.of(users), T1, "run-1");
        assertThat(changed).hasSize(1);
        QaEndpoint c = changed.get(0);
        assertThat(c.id()).isEqualTo(users.id());
        assertThat(c.hitCount()).isEqualTo(2);
        assertThat(c.callCount()).isEqualTo(6);
        assertThat(c.mappedTestKeys()).containsExactly("t1", "t2");
        assertThat(c.lastHitRunId()).isEqualTo("run-1");
        assertThat(c.documented()).isTrue();
    }

    @Test
    void aCallThatMatchesNothingCreatesOneUndocumentedRow() {
        List<QaEndpoint> first = apply(List.of(new ScenarioHits("t1", List.of(hit("POST", "/api/v1/config/qa/ghost/42", 1)))), List.of(),
                T1, "run-1");
        assertThat(first).hasSize(1);
        QaEndpoint ghost = first.get(0);
        assertThat(ghost.documented()).isFalse();
        assertThat(ghost.path()).isEqualTo("/api/v1/config/qa/ghost/{id}");
        assertThat(ghost.module()).isEqualTo("undocumented");
        assertThat(ghost.subModule()).isEqualTo("config");
        assertThat(ghost.privilegeName()).isNull();
        assertThat(ghost.hitCount()).isEqualTo(1);
        assertThat(ghost.firstSeenAt()).isEqualTo(T2);
        List<QaEndpoint> second = apply(List.of(new ScenarioHits("t2", List.of(hit("POST", "/api/v1/config/qa/ghost/7", 1)))), first, T2,
                "run-2");
        assertThat(second).hasSize(1);
        assertThat(second.get(0).id()).isEqualTo(ghost.id());
        assertThat(second.get(0).hitCount()).isEqualTo(2);
        assertThat(second.get(0).mappedTestKeys()).containsExactly("t2", "t1");
    }

    @Test
    void theSubModuleOfAnUndocumentedPathComesFromTheServiceSegmentOrTheFirstSegment() {
        assertThat(apply(List.of(new ScenarioHits("t", List.of(hit("GET", "/health", 1)))), List.of(), T1, "r").get(0).subModule())
                .isEqualTo("health");
        assertThat(apply(List.of(new ScenarioHits("t", List.of(hit("GET", "/", 1)))), List.of(), T1, "r").get(0).subModule())
                .isEqualTo("unknown");
    }

    @Test
    void aNewestRunMovesTheLastHitAnOlderOneDoesNot() {
        QaEndpoint users = row("GET", "/a", true);
        QaEndpoint afterNewest = apply(List.of(new ScenarioHits("t1", List.of(hit("GET", "/a", 1)))), List.of(users), T2, "run-2").get(0);
        QaEndpoint afterOlder = apply(List.of(new ScenarioHits("t2", List.of(hit("GET", "/a", 1)))), List.of(afterNewest), T1, "run-1").get(0);
        assertThat(afterOlder.lastHitAt()).isEqualTo(T2);
        assertThat(afterOlder.lastHitRunId()).isEqualTo("run-2");
        assertThat(afterOlder.hitCount()).isEqualTo(2);
    }

    @Test
    void noScenariosChangeNothing() {
        assertThat(apply(List.of(), List.of(row("GET", "/a", true)), T1, "r")).isEmpty();
    }

    // ---- validation ----

    private static ScenarioCommand scenario(List<QaEndpointHit> hits) {
        return new ScenarioCommand("f.feature", "n", List.of(), null, "PASSED", 1L, null, null, null, null, null, null, hits, null);
    }

    private static List<String> runProblems(List<QaEndpointHit> hits) {
        try {
            QaRunValidator.validate(new com.railcab.config.qa.domain.QaRunCommand("qa", null, "job", 1, null, T1, 1L, null, null, null,
                    null, null, null, null, List.of(scenario(hits))));
            return List.of();
        } catch (QaValidationException e) {
            return e.getProblems();
        }
    }

    @Test
    void goodEndpointHitsAreAccepted() {
        assertThat(runProblems(null)).isEmpty();
        assertThat(runProblems(List.of())).isEmpty();
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a/{id}", 3, List.of(200, 404)), new QaEndpointHit("post", "/b", null, null))))
                .isEmpty();
        List<QaEndpointHit> exactly100 = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            exactly100.add(new QaEndpointHit("GET", "/a/" + i, 1, List.of()));
        }
        assertThat(runProblems(exactly100)).isEmpty();
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/" + "p".repeat(299), 1, null)))).isEmpty();
    }

    @Test
    void badEndpointHitsAreRefused() {
        List<QaEndpointHit> over = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            over.add(new QaEndpointHit("GET", "/a", 1, null));
        }
        assertThat(runProblems(over)).containsExactly("scenarios[0].endpoints: at most 100 entries");
        assertThat(runProblems(java.util.Collections.singletonList(null))).containsExactly("scenarios[0].endpoints[0]: must be an object");
        assertThat(runProblems(List.of(new QaEndpointHit("FETCH", "/a", 1, null)))).anyMatch(p -> p.contains(".method"));
        assertThat(runProblems(List.of(new QaEndpointHit(null, "/a", 1, null)))).anyMatch(p -> p.contains(".method"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "a", 1, null)))).anyMatch(p -> p.contains(".path"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", null, 1, null)))).anyMatch(p -> p.contains(".path"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a b", 1, null)))).anyMatch(p -> p.contains(".path"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/" + "p".repeat(300), 1, null)))).anyMatch(p -> p.contains(".path"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a", 0, null)))).anyMatch(p -> p.contains(".count"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a", 1_000_001, null)))).anyMatch(p -> p.contains(".count"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a", 1, List.of(99))))).anyMatch(p -> p.contains(".status"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a", 1, List.of(600))))).anyMatch(p -> p.contains(".status"));
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a", 1, java.util.Collections.singletonList(null))))).anyMatch(p -> p.contains(".status"));
        List<Integer> many = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            many.add(200);
        }
        assertThat(runProblems(List.of(new QaEndpointHit("GET", "/a", 1, many)))).anyMatch(p -> p.contains(".status"));
    }

    // ---- catalog sync validation ----

    private static QaCatalogEntry entry(String path, String operation, List<String> method) {
        return new QaCatalogEntry(1, "NAME", method, path, "svc", "MOD", "SUB", operation, "text");
    }

    @Test
    void aGoodCatalogIsAccepted() {
        QaEndpointSyncValidator.validate("privilege.json", List.of(entry("/a", "READ", null), entry("/b", null, List.of("GET", "post"))));
        QaEndpointSyncValidator.validate(null, List.of());
    }

    @Test
    void aBadCatalogListsTheProblems() {
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate("s".repeat(101), null)).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).hasSize(2));
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, java.util.Collections.singletonList(null)))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).containsExactly("entries[0]: must be an object"));
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, List.of(entry("a", "READ", null))))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.contains(".path")));
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, List.of(entry("/a", "BROKEN", null))))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.contains(".operation")));
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, List.of(entry("/a", null, null))))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.contains(".method")));
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, List.of(entry("/a", "READ", List.of("FETCH")))))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.contains(".method")));
        QaCatalogEntry tooLong = new QaCatalogEntry(1, "n".repeat(121), null, "/a", "s".repeat(61), "m".repeat(61), "x".repeat(121), "READ",
                "d".repeat(501));
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, List.of(tooLong))).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).hasSize(5));
    }

    @Test
    void moreThanFiveThousandCatalogEntriesAreRefused() {
        List<QaCatalogEntry> many = new ArrayList<>();
        for (int i = 0; i < 5001; i++) {
            many.add(entry("/a/" + i, "READ", null));
        }
        assertThatThrownBy(() -> QaEndpointSyncValidator.validate(null, many)).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).containsExactly("entries: at most 5000 entries"));
        QaEndpointSyncValidator.validate(null, many.subList(0, 5000));
    }
}
