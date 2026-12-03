package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.demand.DemandAlertLimits;
import com.railcab.franchise.domain.demand.DemandAlertNotifier.DemandAlert;
import com.railcab.franchise.domain.demand.DemandAlertRule;
import com.railcab.franchise.domain.demand.DemandAlertStore;
import com.railcab.franchise.domain.demand.DemandAlertStore.HotPlace;
import com.railcab.franchise.support.FakeUamAccess;

/** The demand alert run: each organization's own rule, who is told, claims before sending, and one failure never stops the rest. */
class DemandAlertServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");
    private static final HotPlace NUZVID = new HotPlace("loc-1", "NZ", "Nuzvid", "TOWN", "RIDE", 30);
    private static final HotPlace GUDIVADA = new HotPlace("loc-2", "GV", "Gudivada", "TOWN", "RIDE", 26);

    private final FakeStore store = new FakeStore();
    private final Map<String, DemandAlertRule> rules = new HashMap<>();
    private final List<DemandAlert> sent = new ArrayList<>();
    private final FakeUamAccess uam = new FakeUamAccess();
    private final DemandAlertService service = new DemandAlertService(store,
            tenant -> rules.getOrDefault(tenant, new DemandAlertRule(25, 30, 30, List.of())), sent::add, uam,
            new DemandAlertLimits(10, 5), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void eachHotPlaceIsClaimedAndReportedOnceWithTheOrganizationsRule() {
        store.tenants.add("org-a");
        store.hot.put("org-a", List.of(NUZVID, GUDIVADA));
        rules.put("org-a", new DemandAlertRule(25, 14, 60, List.of("plan@a.co")));

        assertThat(service.run()).isEqualTo(2);
        assertThat(sent).extracting(a -> a.place().name()).containsExactly("Nuzvid", "Gudivada");
        assertThat(sent.get(0).recipients()).containsExactly("plan@a.co");
        assertThat(sent.get(0).rule().windowDays()).isEqualTo(14);
        assertThat(store.since).isEqualTo(NOW.minus(Duration.ofDays(14)));
        assertThat(store.repeatSince).isEqualTo(NOW.minus(Duration.ofDays(60)));
        assertThat(store.threshold).isEqualTo(25);
        assertThat(store.limit).isEqualTo(5);
        assertThat(store.tenantsSince).isEqualTo(NOW.minus(Duration.ofDays(365)));

        // The next run finds them claimed already and sends nothing more.
        assertThat(service.run()).isZero();
        assertThat(sent).hasSize(2);
    }

    @Test
    void withoutOwnRecipientsTheSupportEmailIsTold() {
        store.tenants.add("org-a");
        store.hot.put("org-a", List.of(NUZVID));
        uam.supportEmails.put("org-a", " help@a.co ");

        service.run();

        assertThat(sent).singleElement().extracting(DemandAlert::recipients).isEqualTo(List.of("help@a.co"));
    }

    @Test
    void anOrganizationWithNobodyToTellIsSkippedWithoutClaimingSoItIsToldLater() {
        store.tenants.add("org-a");
        store.hot.put("org-a", List.of(NUZVID));

        assertThat(service.run()).isZero();
        assertThat(store.claimed).isEmpty();

        uam.supportEmails.put("org-a", "help@a.co");
        assertThat(service.run()).isEqualTo(1);
    }

    @Test
    void anOrganizationThatSwitchedTheAlertOffIsNotRead() {
        store.tenants.add("org-a");
        store.hot.put("org-a", List.of(NUZVID));
        rules.put("org-a", new DemandAlertRule(0, 30, 30, List.of("plan@a.co")));

        assertThat(service.run()).isZero();
        assertThat(store.since).isNull();
    }

    @Test
    void oneOrganizationsFailureDoesNotStopTheOthers() {
        store.tenants.addAll(List.of("org-broken", "org-b"));
        store.hot.put("org-b", List.of(NUZVID));
        rules.put("org-b", new DemandAlertRule(25, 30, 30, List.of("plan@b.co")));

        assertThat(service.run()).isEqualTo(1);
        assertThat(sent).singleElement().extracting(DemandAlert::tenantId).isEqualTo("org-b");
    }

    /** Organizations, hot places and claims in memory; "org-broken" fails like a database outage. */
    private static final class FakeStore implements DemandAlertStore {
        final List<String> tenants = new ArrayList<>();
        final Map<String, List<HotPlace>> hot = new HashMap<>();
        final Set<String> claimed = new HashSet<>();
        Instant tenantsSince;
        Instant since;
        Instant repeatSince;
        int threshold;
        int limit;

        @Override
        public List<String> tenantsWithVotesSince(Instant since, int max) {
            tenantsSince = since;
            return tenants.stream().limit(max).toList();
        }

        @Override
        public List<HotPlace> hotPlaces(String tenantId, Instant since, int threshold, Instant repeatSince, int limit) {
            if (tenantId.equals("org-broken")) {
                throw new IllegalStateException("database down");
            }
            this.since = since;
            this.threshold = threshold;
            this.repeatSince = repeatSince;
            this.limit = limit;
            return hot.getOrDefault(tenantId, List.of()).stream().filter(p -> !claimed.contains(tenantId + p.locationId())).toList();
        }

        @Override
        public boolean claim(String tenantId, HotPlace place, Instant now, Instant repeatSince) {
            return claimed.add(tenantId + place.locationId());
        }
    }
}
