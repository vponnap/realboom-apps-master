package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.demand.DemandAlertStore.HotPlace;
import com.railcab.franchise.domain.demand.DemandIntent;
import com.railcab.franchise.domain.demand.DemandVoteStore;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * The demand alert's reads on a real PostgreSQL: a place's own votes in the period against the threshold, places a franchise
 * covers left out, a report within the repeat period left out, a claim taken exactly once, and one organization's votes never
 * counted for another.
 */
class DemandAlertOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "RIDE";
    private static final Instant NOW = PostgresTestDatabase.NOW;
    private static final Instant MONTH_AGO = NOW.minus(Duration.ofDays(30));

    private PostgresTestDatabase db;
    private JdbcDemandVoteStore votes;
    private JdbcDemandAlertStore alerts;
    private FranchiseService franchises;
    private Location krishna;
    private Location nuzvid;
    private Location gudivada;
    private int voter;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        JdbcLocationStore locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        FranchiseNotifier quiet = new FranchiseNotifier() {
            @Override
            public void welcome(FranchiseWelcome welcome) {
            }

            @Override
            public boolean moreAgentsRequested(MoreAgentsRequest request) {
                return true;
            }
        };
        franchises = new FranchiseService(new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK), new FakeUamAccess(),
                new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), db.transaction(), quiet,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations);
        votes = new JdbcDemandVoteStore(db.jdbc());
        alerts = new JdbcDemandAlertStore(db.jdbc());
        Location state = locations.insert(new Location(null, "IN", LocationType.STATE, "AP", "Andhra Pradesh", null, true, 0, 0, null, null));
        krishna = locations.insert(new Location(null, "IN", LocationType.DISTRICT, "AP-KR", "Krishna", LocationRef.of(state), true, 0, 0, null, null));
        nuzvid = locations.insert(new Location(null, "IN", LocationType.TOWN, "NZ-AP-KR", "Nuzvid", LocationRef.of(krishna), true, 0, 0, null, null));
        gudivada = locations.insert(new Location(null, "IN", LocationType.TOWN, "GV-AP-KR", "Gudivada", LocationRef.of(krishna), true, 0, 0, null, null));
    }

    private void votes(String tenant, Location where, String app, int count, Instant at) {
        for (int i = 0; i < count; i++) {
            votes.record(new DemandVoteStore.Vote(tenant, where.id(), app, "u" + (voter++), DemandIntent.CUSTOMER, at));
        }
    }

    private List<HotPlace> hot(String tenant, int threshold) {
        return alerts.hotPlaces(tenant, MONTH_AGO, threshold, MONTH_AGO, 50);
    }

    @Test
    void aPlaceIsHotOnlyWithEnoughOwnVotesInThePeriod() {
        votes(A, nuzvid, RIDE, 3, NOW.minus(Duration.ofDays(1)));
        votes(A, nuzvid, RIDE, 5, NOW.minus(Duration.ofDays(31)));
        votes(A, gudivada, RIDE, 2, NOW);
        votes(A, gudivada, "MATRIMONY", 4, NOW);

        assertThat(hot(A, 3)).extracting(HotPlace::name, HotPlace::applicationCode, HotPlace::votes)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Gudivada", "MATRIMONY", 4L),
                        org.assertj.core.groups.Tuple.tuple("Nuzvid", RIDE, 3L));
        assertThat(hot(A, 4)).extracting(HotPlace::code).containsExactly("GV-AP-KR");
        // The district above has 9 votes in the period but none of its own: it is not reported.
        assertThat(hot(A, 1)).extracting(HotPlace::locationId).doesNotContain(krishna.id());
        assertThat(alerts.hotPlaces(A, MONTH_AGO, 3, MONTH_AGO, 1)).hasSize(1);
    }

    @Test
    void aPlaceAnActiveFranchiseCoversForThatApplicationIsLeftOut() {
        votes(A, nuzvid, RIDE, 3, NOW);
        votes(A, nuzvid, "MATRIMONY", 3, NOW);
        franchises.create(A, "admin-1", new CreateFranchiseCommand(
                List.of(new ApplicationTerms(RIDE, 5, new BigDecimal("100000")).withLocation(krishna.id())), null, "o@x.co", "Owner", "9999"));

        assertThat(hot(A, 3)).extracting(HotPlace::applicationCode).containsExactly("MATRIMONY");
        // Another organization's franchise never hides this organization's demand.
        votes(B, nuzvid, RIDE, 3, NOW);
        assertThat(hot(B, 3)).extracting(HotPlace::applicationCode).containsExactly(RIDE);
    }

    @Test
    void aClaimIsTakenOnceAndAgainOnlyAfterTheRepeatPeriod() {
        votes(A, nuzvid, RIDE, 3, NOW);
        HotPlace place = hot(A, 3).get(0);

        assertThat(alerts.claim(A, place, NOW, MONTH_AGO)).isTrue();
        assertThat(alerts.claim(A, place, NOW, MONTH_AGO)).isFalse();
        assertThat(hot(A, 3)).isEmpty();
        // Another organization has its own reports.
        votes(B, nuzvid, RIDE, 3, NOW);
        assertThat(alerts.claim(B, hot(B, 3).get(0), NOW, MONTH_AGO)).isTrue();

        Instant later = NOW.plus(Duration.ofDays(31));
        Instant laterRepeat = later.minus(Duration.ofDays(30));
        assertThat(alerts.hotPlaces(A, MONTH_AGO, 3, laterRepeat, 50)).hasSize(1);
        assertThat(alerts.claim(A, place, later, laterRepeat)).isTrue();
        assertThat(db.jdbc().getJdbcTemplate().queryForObject(
                "select alerted_at from demand_alert_sent where tenant_id = 'org-a'", java.sql.Timestamp.class).toInstant()).isEqualTo(later);
    }

    @Test
    void theOrganizationsWithRecentVotesAreListed() {
        votes(A, nuzvid, RIDE, 1, NOW);
        votes(B, nuzvid, RIDE, 1, NOW.minus(Duration.ofDays(400)));

        assertThat(alerts.tenantsWithVotesSince(NOW.minus(Duration.ofDays(365)), 10)).containsExactly(A);
        assertThat(alerts.tenantsWithVotesSince(NOW.minus(Duration.ofDays(500)), 10)).containsExactly(A, B);
        assertThat(alerts.tenantsWithVotesSince(NOW.minus(Duration.ofDays(500)), 1)).containsExactly(A);
    }
}
