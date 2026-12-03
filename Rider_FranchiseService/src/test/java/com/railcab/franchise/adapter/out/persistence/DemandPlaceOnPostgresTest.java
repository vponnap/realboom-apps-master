package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
import com.railcab.franchise.domain.demand.DemandPlace;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * The place for the "ask for service here" prompt on a real PostgreSQL: by a map point (the place of the operating city there)
 * or by a profile city name (and state), whether a franchise covers it for the application, and only the caller's organization's
 * franchises counting.
 */
class DemandPlaceOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "RIDE";

    private PostgresTestDatabase db;
    private FakeUamAccess uam;
    private FranchiseService franchises;
    private DemandVoteService demand;
    private final Map<String, String> cityPlaces = new HashMap<>();
    private Location krishna;
    private Location nuzvid;
    private Location guntur;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        uam = new FakeUamAccess();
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
        franchises = new FranchiseService(new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK), uam,
                new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), db.transaction(), quiet,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations);
        // The point "16,80" is in an operating city linked to Nuzvid; "17,81" is in a city linked to no place.
        demand = new DemandVoteService(new JdbcDemandVoteStore(db.jdbc()), locations, uam, PostgresTestDatabase.CLOCK,
                (lat, lng, tenant) -> Optional.ofNullable(cityPlaces.get((int) lat + "," + (int) lng)));
        Location ap = place(locations, LocationType.STATE, "AP", "Andhra Pradesh", null);
        Location ts = place(locations, LocationType.STATE, "TS", "Telangana", null);
        krishna = place(locations, LocationType.DISTRICT, "AP-KR", "Krishna", ap);
        Location khammam = place(locations, LocationType.DISTRICT, "TS-KH", "Khammam", ts);
        nuzvid = place(locations, LocationType.TOWN, "NZ-AP-KR", "Nuzvid", krishna);
        guntur = place(locations, LocationType.CITY, "GNT-AP", "Guntur", ap);
        // Two towns of the same name in two states: only the state tells them apart.
        place(locations, LocationType.TOWN, "MD-AP-KR", "Madhira", krishna);
        place(locations, LocationType.TOWN, "MD-TS-KH", "Madhira", khammam);
        cityPlaces.put("16,80", nuzvid.id());
    }

    private static Location place(JdbcLocationStore locations, LocationType type, String code, String name, Location parent) {
        return locations.insert(new Location(null, "IN", type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    @Test
    void aPointFindsThePlaceOfItsCityAndAPointWithoutAPlaceFindsNothing() {
        DemandPlace found = demand.place(A, "ride", 16.5, 80.6, null, null);

        assertThat(found.found()).isTrue();
        assertThat(found.locationId()).isEqualTo(nuzvid.id());
        assertThat(found.name()).isEqualTo("Nuzvid");
        assertThat(found.type()).isEqualTo("TOWN");
        assertThat(found.covered()).isFalse();
        assertThat(demand.place(A, RIDE, 17.1, 81.2, null, null).found()).isFalse();
    }

    @Test
    void aProfileCityFindsTheOneCityOrTownOfThatNameAndTheStateSettlesTwoOfThem() {
        assertThat(demand.place(A, RIDE, null, null, " guntur ", null).locationId()).isEqualTo(guntur.id());
        assertThat(demand.place(A, RIDE, null, null, "Madhira", null).found()).as("two towns of that name").isFalse();
        assertThat(demand.place(A, RIDE, null, null, "Madhira", "telangana").code()).isEqualTo("MD-TS-KH");
        assertThat(demand.place(A, RIDE, null, null, "Krishna", null).found()).as("a district is not a city").isFalse();
        assertThat(demand.place(A, RIDE, null, null, "Atlantis", null).found()).isFalse();
    }

    @Test
    void aPlaceAFranchiseCoversIsMarkedForThatApplicationAndOrganizationOnly() {
        FranchiseView held = franchises.create(A, "admin-1", new CreateFranchiseCommand(
                List.of(new ApplicationTerms(RIDE, 5, new BigDecimal("100000")).withLocation(krishna.id())), null, "o@x.co", "Owner", "9999"));

        DemandPlace covered = demand.place(A, RIDE, 16.5, 80.6, null, null);
        assertThat(covered.covered()).isTrue();
        assertThat(covered.coveringFranchiseCode()).isEqualTo(held.code());
        assertThat(demand.place(A, "MATRI", 16.5, 80.6, null, null).covered()).as("another application").isFalse();
        assertThat(demand.place(B, RIDE, 16.5, 80.6, null, null).covered()).as("another organization").isFalse();
        assertThat(demand.place(A, RIDE, null, null, "Guntur", null).covered()).as("a place outside the franchise").isFalse();
    }

    @Test
    void aBadQueryOrAnApplicationTheOrganizationDoesNotUseIsRefused() {
        assertThatThrownBy(() -> demand.place(A, RIDE, null, null, " ", null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> demand.place(A, RIDE, 16.5, null, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> demand.place(A, " ", 16.5, 80.6, null, null)).isInstanceOf(FranchiseException.class);
        uam.everyoneSubscribed = false;
        assertThatThrownBy(() -> demand.place(A, RIDE, 16.5, 80.6, null, null)).isInstanceOf(FranchiseException.class);
    }
}
