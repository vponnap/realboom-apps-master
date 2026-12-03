package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.DemandVoteService;
import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.demand.DemandConstants;
import com.railcab.franchise.domain.demand.DemandIntent;
import com.railcab.franchise.domain.demand.DemandVoteStore.PlaceDemand;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * Demand votes on a real PostgreSQL: one vote per person, place and application; the planning view rolls votes up to the places
 * above, drills down by parent, marks covered places, filters by period, pages, and never shows one organization's votes to
 * another.
 */
class DemandVotesOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "RIDE";

    private PostgresTestDatabase db;
    private FakeUamAccess uam;
    private JdbcLocationStore locations;
    private FranchiseService franchises;
    private DemandVoteService demand;
    private Location state;
    private Location krishna;
    private Location nuzvid;
    private Location gudivada;
    private Location guntur;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        uam = new FakeUamAccess();
        locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        FranchiseNotifier quiet = new FranchiseNotifier() {
            @Override
            public void welcome(FranchiseWelcome welcome) {
            }

            @Override
            public boolean moreAgentsRequested(MoreAgentsRequest request) {
                return true;
            }
        };
        franchises = new FranchiseService(new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK), uam,
                new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), db.transaction(), quiet,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations);
        demand = new DemandVoteService(new JdbcDemandVoteStore(db.jdbc()), locations, uam, PostgresTestDatabase.CLOCK);
        state = place(LocationType.STATE, "AP", "Andhra Pradesh", null);
        krishna = place(LocationType.DISTRICT, "AP-KR", "Krishna", state);
        nuzvid = place(LocationType.TOWN, "NZ-AP-KR", "Nuzvid", krishna);
        gudivada = place(LocationType.TOWN, "GV-AP-KR", "Gudivada", krishna);
        guntur = place(LocationType.DISTRICT, "AP-GU", "Guntur", state);
    }

    private Location place(LocationType type, String code, String name, Location parent) {
        return locations.insert(new Location(null, "IN", type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    private boolean vote(String tenant, String user, Location where, DemandIntent intent) {
        return demand.vote(tenant, user, RIDE, where.id(), intent).recorded();
    }

    private List<PlaceDemand> under(String tenant, Location parent) {
        return demand.summary(tenant, RIDE, parent == null ? null : parent.id(), null, null, new Paging.Query(0, 20)).items();
    }

    @Test
    void aPersonCountsOncePerPlaceAndApplication() {
        assertThat(vote(A, "u1", nuzvid, DemandIntent.CUSTOMER)).isTrue();
        assertThat(vote(A, "u1", nuzvid, DemandIntent.PARTNER)).isFalse();
        assertThat(vote(A, "u1", gudivada, DemandIntent.CUSTOMER)).isTrue();
        assertThat(demand.vote(A, "u1", "MATRIMONY", nuzvid.id(), DemandIntent.CUSTOMER).recorded()).isTrue();

        assertThat(under(A, krishna)).extracting(PlaceDemand::name, PlaceDemand::total)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("Nuzvid", 1L), org.assertj.core.groups.Tuple.tuple("Gudivada", 1L));
    }

    @Test
    void aDeletedAccountIsDetachedFromItsVotesEverywhereButTheCountsStay() {
        vote(A, "u1", nuzvid, DemandIntent.CUSTOMER);
        vote(A, "u1", gudivada, DemandIntent.PARTNER);
        vote(B, "u1", nuzvid, DemandIntent.CUSTOMER);
        vote(A, "u2", nuzvid, DemandIntent.CUSTOMER);

        assertThat(demand.eraseVoter("u1")).isEqualTo(3);

        assertThat(db.jdbc().getJdbcTemplate().queryForObject(
                "select count(*) from location_demand_vote where user_id = 'u1'", Integer.class)).isZero();
        assertThat(db.jdbc().getJdbcTemplate().queryForList(
                "select user_id from location_demand_vote where user_id like 'erased:%'", String.class))
                .hasSize(3).doesNotHaveDuplicates();
        assertThat(under(A, krishna)).extracting(PlaceDemand::total).containsExactlyInAnyOrder(2L, 1L);
        assertThat(under(B, krishna)).singleElement().extracting(PlaceDemand::total).isEqualTo(1L);
        // Another person is untouched, and repeating the erasure changes nothing.
        assertThat(db.jdbc().getJdbcTemplate().queryForObject(
                "select count(*) from location_demand_vote where user_id = 'u2'", Integer.class)).isEqualTo(1);
        assertThat(demand.eraseVoter("u1")).isZero();
        assertThatThrownBy(() -> demand.eraseVoter(" ")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void theApplicationCodesSpellingNeverCountsAPersonTwice() {
        assertThat(demand.vote(A, "u1", "ride", nuzvid.id(), DemandIntent.CUSTOMER).recorded()).isTrue();
        assertThat(demand.vote(A, "u1", " Ride ", nuzvid.id(), DemandIntent.CUSTOMER).recorded()).isFalse();
        assertThat(vote(A, "u1", nuzvid, DemandIntent.CUSTOMER)).isFalse();

        assertThat(demand.summary(A, "ride", krishna.id(), null, null, new Paging.Query(0, 20)).items())
                .singleElement().extracting(PlaceDemand::total).isEqualTo(1L);
        assertThat(db.jdbc().getJdbcTemplate().queryForObject("select application_code from location_demand_vote", String.class))
                .isEqualTo("RIDE");
    }

    @Test
    void votesRollUpToThePlacesAboveAndAreSplitByIntent() {
        vote(A, "u1", nuzvid, DemandIntent.CUSTOMER);
        vote(A, "u2", nuzvid, DemandIntent.CUSTOMER);
        vote(A, "u3", nuzvid, DemandIntent.PARTNER);
        vote(A, "u4", gudivada, DemandIntent.PROVIDER);
        vote(A, "u5", guntur, DemandIntent.CUSTOMER);

        assertThat(under(A, null)).singleElement().satisfies(top -> {
            assertThat(top.name()).isEqualTo("Andhra Pradesh");
            assertThat(top.total()).isEqualTo(5);
        });
        List<PlaceDemand> districts = under(A, state);
        assertThat(districts).extracting(PlaceDemand::name).containsExactly("Krishna", "Guntur");
        PlaceDemand k = districts.get(0);
        assertThat(k.total()).isEqualTo(4);
        assertThat(k.customers()).isEqualTo(2);
        assertThat(k.providers()).isEqualTo(1);
        assertThat(k.partners()).isEqualTo(1);
        assertThat(under(A, krishna)).extracting(PlaceDemand::name).containsExactly("Nuzvid", "Gudivada");
    }

    @Test
    void oneOrganizationNeverSeesAnothersVotes() {
        vote(A, "u1", nuzvid, DemandIntent.CUSTOMER);
        vote(B, "u9", nuzvid, DemandIntent.CUSTOMER);
        vote(B, "u8", nuzvid, DemandIntent.CUSTOMER);

        assertThat(under(A, krishna)).singleElement().extracting(PlaceDemand::total).isEqualTo(1L);
        assertThat(under(B, krishna)).singleElement().extracting(PlaceDemand::total).isEqualTo(2L);
        assertThat(under("org-c", null)).isEmpty();
    }

    @Test
    void aPlaceAFranchiseAlreadyCoversIsMarkedWithItsCode() {
        vote(A, "u1", nuzvid, DemandIntent.CUSTOMER);
        vote(A, "u2", guntur, DemandIntent.CUSTOMER);
        FranchiseView held = franchises.create(A, "admin-1", new CreateFranchiseCommand(
                List.of(new ApplicationTerms(RIDE, 5, new BigDecimal("100000")).withLocation(krishna.id())), null, "o@x.co", "Owner", "9999"));

        assertThat(under(A, krishna)).singleElement().satisfies(n -> {
            assertThat(n.covered()).isTrue();
            assertThat(n.coveringFranchiseCode()).isEqualTo(held.code());
        });
        assertThat(under(A, state)).filteredOn(d -> d.name().equals("Guntur")).singleElement()
                .extracting(PlaceDemand::covered).isEqualTo(false);
        // Another organization's franchise never marks this organization's places.
        assertThat(under(B, krishna)).isEmpty();
    }

    @Test
    void thePeriodFilterAndPagingApply() {
        vote(A, "u1", nuzvid, DemandIntent.CUSTOMER);
        vote(A, "u2", gudivada, DemandIntent.CUSTOMER);
        vote(A, "u3", gudivada, DemandIntent.CUSTOMER);
        Instant at = PostgresTestDatabase.NOW;

        assertThat(demand.summary(A, RIDE, krishna.id(), at.plusSeconds(1), null, new Paging.Query(0, 20)).items()).isEmpty();
        assertThat(demand.summary(A, RIDE, krishna.id(), at, at.plusSeconds(1), new Paging.Query(0, 20)).items()).hasSize(2);
        Paging.Result<PlaceDemand> first = demand.summary(A, RIDE, krishna.id(), null, null, new Paging.Query(0, 1));
        assertThat(first.items()).extracting(PlaceDemand::name).containsExactly("Gudivada");
        assertThat(first.totalElements()).isEqualTo(2);
        assertThat(demand.summary(A, RIDE, krishna.id(), null, null, new Paging.Query(1, 1)).items())
                .extracting(PlaceDemand::name).containsExactly("Nuzvid");
        assertThatThrownBy(() -> demand.summary(A, RIDE, null, at, at, new Paging.Query(0, 20))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void aVoteNeedsAPersonAUsablePlaceAndAnApplicationTheOrganizationUses() {
        assertThat(refusal(() -> demand.vote(A, null, RIDE, nuzvid.id(), DemandIntent.CUSTOMER)).kind()).isEqualTo(FranchiseException.Kind.FORBIDDEN);
        assertThat(refusal(() -> demand.vote(A, "u1", RIDE, "no-such-place", DemandIntent.CUSTOMER)).getMessage())
                .isEqualTo(DemandConstants.PLACE_NOT_FOUND);
        db.jdbc().getJdbcTemplate().update("update location set active = false where id = ?", krishna.id());
        assertThat(refusal(() -> demand.vote(A, "u1", RIDE, nuzvid.id(), DemandIntent.CUSTOMER)).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        uam.everyoneSubscribed = false;
        assertThat(refusal(() -> demand.vote(A, "u1", RIDE, guntur.id(), DemandIntent.CUSTOMER)).getMessage())
                .isEqualTo(DemandConstants.APPLICATION_NOT_OFFERED);
        assertThat(refusal(() -> demand.vote(A, "u1", RIDE, guntur.id(), null)).kind()).isEqualTo(FranchiseException.Kind.INVALID);
        assertThat(refusal(() -> demand.vote(A, "u1", " ", guntur.id(), DemandIntent.CUSTOMER)).kind()).isEqualTo(FranchiseException.Kind.INVALID);
        assertThat(under(A, null)).isEmpty();
    }

    private static FranchiseException refusal(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        Throwable thrown = org.assertj.core.api.Assertions.catchThrowable(call);
        assertThat(thrown).isInstanceOf(FranchiseException.class);
        return (FranchiseException) thrown;
    }
}
