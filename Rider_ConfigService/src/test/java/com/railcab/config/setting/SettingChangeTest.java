package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import com.railcab.config.common.ConfigException;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValueHistory;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** LOW changes apply at once; history, versions and rollback; concurrency. */
class SettingChangeTest extends ConfigIntegrationTest {

    @Autowired
    private SettingChangeService changes;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private ConfigValueHistoryRepository history;
    @Autowired
    private SettingQueryService queries;

    @Test
    void aLowRiskChangeAppliesImmediatelyWithHistoryAndAnOutboxEvent() {
        ChangeOutcome outcome = changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "busy season", null, ADMIN);

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(outcome.version()).isEqualTo(1);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("20");
        assertThat(workflow.calls()).isEmpty();

        ConfigValueHistory h = history.findRecent("t.lowInt", 5).get(0);
        assertThat(h.getAction().name()).isEqualTo("SET");
        assertThat(h.getOldValue()).isNull();
        assertThat(h.getNewValue()).isEqualTo("20");
        assertThat(h.getMaker()).isEqualTo("admin-1");
        assertThat(h.getChecker()).isNull();
        assertThat(h.getReason()).isEqualTo("busy season");
        assertThat(h.getCreatedAt()).isEqualTo(clock.instant());

        List<String> payloads = jdbc.queryForList("select payload from config_outbox where published_at is null", String.class);
        assertThat(payloads).hasSize(1);
        assertThat(payloads.get(0)).contains("\"version\":1").contains("\"keys\":[\"t.lowInt\"]")
                .contains("\"scopeType\":\"GLOBAL\"").contains("\"scopeId\":\"\"");
    }

    @Test
    void changingAgainRecordsTheOldValue() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "30", "b", null, ADMIN);
        ConfigValueHistory latest = history.findRecent("t.lowInt", 1).get(0);
        assertThat(latest.getOldValue()).isEqualTo("20");
        assertThat(latest.getNewValue()).isEqualTo("30");
        assertThat(latest.getVersion()).isEqualTo(2);
    }

    @Test
    void removingACityOverrideFallsBackToGlobalAndIsAudited() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "35", "b", null, ADMIN);

        ChangeOutcome removed = changes.remove("t.lowInt", ScopeType.CITY, "BLR", "no longer needed", ADMIN);

        assertThat(removed.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(resolver.resolveOne("t.lowInt", "BLR").value()).isEqualTo("20");
        ConfigValueHistory h = history.findRecent("t.lowInt", 1).get(0);
        assertThat(h.getAction().name()).isEqualTo("REMOVE");
        assertThat(h.getOldValue()).isEqualTo("35");
        assertThat(h.getNewValue()).isNull();
        assertThatThrownBy(() -> changes.remove("t.lowInt", ScopeType.CITY, "BLR", "again", ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("no override"));
    }

    @Test
    void versionsAreStrictlyIncreasingAcrossKeysAndScopes() {
        List<Long> versions = new ArrayList<>();
        versions.add(changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN).version());
        versions.add(changes.set("t.lowDecimal", ScopeType.GLOBAL, null, "2", "b", null, ADMIN).version());
        versions.add(changes.set("t.lowInt", ScopeType.CITY, "DEL", "40", "c", null, ADMIN).version());
        versions.add(changes.remove("t.lowInt", ScopeType.CITY, "DEL", "d", ADMIN).version());
        assertThat(versions).containsExactly(1L, 2L, 3L, 4L);
        assertThat(resolver.resolve(null, List.of("t.lowInt")).version()).isEqualTo(4);
    }

    @Test
    void concurrentChangesGetDistinctVersionsAndNoneIsLost() throws Exception {
        int threads = 6;
        int perThread = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Long>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int thread = t;
                for (int i = 0; i < perThread; i++) {
                    final int n = i;
                    Callable<Long> job = () -> {
                        // alternate values so the "unchanged" rule never fires; spread over keys and scopes
                        String key = thread % 2 == 0 ? "t.lowInt" : "t.ttlSeconds";
                        String city = thread < 2 ? null : (thread < 4 ? "BLR" : "DEL");
                        ScopeType scope = city == null ? ScopeType.GLOBAL : ScopeType.CITY;
                        String value = Integer.toString(10 + thread * 10 + n);
                        return changes.set(key, scope, city, value, "concurrent", null, ADMIN).version();
                    };
                    futures.add(pool.submit(job));
                }
            }
            Set<Long> versions = new java.util.HashSet<>();
            for (Future<Long> f : futures) {
                versions.add(f.get(60, TimeUnit.SECONDS));
            }
            assertThat(versions).hasSize(threads * perThread);
            assertThat(versions).allMatch(v -> v >= 1 && v <= threads * perThread);
            assertThat(jdbc.queryForObject("select count(distinct version) from config_value_history", Integer.class))
                    .isEqualTo(threads * perThread);
            assertThat(jdbc.queryForObject("select current_version from config_version_counter", Long.class))
                    .isEqualTo((long) threads * perThread);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rollbackRestoresTheValueAfterAGivenVersion() {
        long v1 = changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN).version();
        long v2 = changes.set("t.lowInt", ScopeType.GLOBAL, null, "30", "b", null, ADMIN).version();
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "c", null, ADMIN);

        ChangeOutcome outcome = changes.rollback("t.lowInt", ScopeType.GLOBAL, null, v2, null, "back to 30", ADMIN);

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(outcome.version()).isEqualTo(4);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("30");
        ConfigValueHistory h = history.findRecent("t.lowInt", 1).get(0);
        assertThat(h.getAction().name()).isEqualTo("ROLLBACK");
        assertThat(h.getOldValue()).isEqualTo("40");
        assertThat(h.getNewValue()).isEqualTo("30");

        // by history id, and "before the first change" means no stored value (the catalog default)
        Long firstHistoryId = history.findLatestUpTo("t.lowInt", ScopeType.GLOBAL, "", v1).orElseThrow().getId();
        changes.rollback("t.lowInt", ScopeType.GLOBAL, null, null, firstHistoryId, "back to 20", ADMIN);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("20");
        changes.rollback("t.lowInt", ScopeType.GLOBAL, null, 0L, null, "back to nothing", ADMIN);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("10");
        assertThat(resolver.resolveOne("t.lowInt", null).source().name()).isEqualTo("DEFAULT");
    }

    @Test
    void rollbackNeedsExactlyOneTargetAndAMatchingHistoryEntry() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowDecimal", ScopeType.GLOBAL, null, "2", "b", null, ADMIN);
        Long otherKey = history.findRecent("t.lowDecimal", 1).get(0).getId();

        assertThatThrownBy(() -> changes.rollback("t.lowInt", ScopeType.GLOBAL, null, null, null, "r", ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> changes.rollback("t.lowInt", ScopeType.GLOBAL, null, 1L, otherKey, "r", ADMIN))
                .isInstanceOf(ConfigException.class);
        assertThatThrownBy(() -> changes.rollback("t.lowInt", ScopeType.GLOBAL, null, null, otherKey, "r", ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("does not belong"));
    }

    @Test
    void detailListsGlobalValueCityOverridesAndRecentChanges() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "DEL", "25", "b", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "35", "c", null, ADMIN);

        var detail = queries.detail("t.lowInt");
        assertThat(detail.globalValue().value()).isEqualTo("20");
        assertThat(detail.cityOverrides()).extracting(v -> v.cityCode()).containsExactly("BLR", "DEL");
        assertThat(detail.recentChanges()).hasSize(3);
        assertThat(detail.recentChanges().get(0).version()).isEqualTo(3);

        var list = queries.list("Test", "lowint", null, 0, 50);
        assertThat(list.content()).hasSize(1);
        assertThat(list.content().get(0).cityOverrideCount()).isEqualTo(2);
        assertThat(queries.list(null, null, com.railcab.config.definition.model.Risk.HIGH, 0, 50).content())
                .extracting(s -> s.definition().key()).containsExactlyInAnyOrder("t.highInt", "t.highGlobal", "t.highJson");

        var perCity = queries.history("t.lowInt", ScopeType.CITY, "blr", 0, 10);
        assertThat(perCity.content()).hasSize(1);
        assertThat(queries.history("t.lowInt", null, null, 0, 10).totalElements()).isEqualTo(3);
        assertThat(queries.history("t.lowInt", ScopeType.GLOBAL, null, 0, 10).totalElements()).isEqualTo(1);
    }

    @Test
    void aFutureEffectiveFromOnAnOverrideForALaterTimeStaysPendingUntilActivated() {
        // covered in depth by ScheduledActivationTest; here only the "past instant means now" rule
        ChangeOutcome outcome = changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "r", clock.instant().minus(Duration.ofHours(1)), ADMIN);
        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
    }
}
