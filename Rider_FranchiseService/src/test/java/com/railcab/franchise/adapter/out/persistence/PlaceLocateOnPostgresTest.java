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

import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.application.PlaceLocateService;
import com.railcab.franchise.application.SaleOperatorService;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.PlaceCoverage.CoveringFranchise;
import com.railcab.franchise.domain.demand.PlaceLocator;
import com.railcab.franchise.domain.location.LocatedPlace;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.location.PlaceCentroid;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * The place of a map point and the franchise of a pickup point, on a real PostgreSQL with the V25 centres: a ward franchise is found
 * from a point inside the ward (and a city one from a point elsewhere in the city), the organization's city anchors the walk, an
 * ONBOARDING franchise is skipped, and organization B never reaches organization A's franchise.
 */
class PlaceLocateOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "BESTRIDE_RIDER_APP";

    /** A point inside ward 12 of Vijayawada, a point in the city but in no ward, and a point far outside. */
    private static final double[] IN_WARD_12 = {16.5105, 80.6305};
    private static final double[] IN_CITY_ONLY = {16.4800, 80.6900};
    private static final double[] FAR_AWAY = {28.6139, 77.2090};

    private PostgresTestDatabase db;
    private JdbcLocationStore locations;
    private JdbcPlaceGeometryStore geometry;
    private FranchiseService franchises;
    private final Map<String, String> cityOfOrganization = new HashMap<>();
    private PlaceLocateService locator;
    private SaleOperatorService operators;
    private Location city;
    private Location ward12;
    private Location ward13;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        geometry = new JdbcPlaceGeometryStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        FranchiseNotifier quiet = new FranchiseNotifier() {
            @Override
            public void welcome(FranchiseWelcome welcome) {
            }

            @Override
            public boolean moreAgentsRequested(MoreAgentsRequest request) {
                return true;
            }
        };
        FakeUamAccess uam = new FakeUamAccess();
        uam.applications.add(RIDE);
        franchises = new FranchiseService(new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK), uam,
                new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), db.transaction(), quiet,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations);
        PlaceLocator cities = (lat, lng, tenant) -> Optional.ofNullable(cityOfOrganization.get(tenant));
        locator = new PlaceLocateService(geometry, locations, cities);
        operators = new SaleOperatorService(new JdbcPlaceCoverage(db.jdbc()), locations, locator);

        Location state = place(LocationType.STATE, "AP", "Andhra Pradesh", null);
        Location district = place(LocationType.DISTRICT, "AP-KR", "Krishna", state);
        city = place(LocationType.CITY, "VJW-AP", "Vijayawada", district);
        ward12 = place(LocationType.WARD, "VJW-W12", "Ward 12", city);
        ward13 = place(LocationType.WARD, "VJW-W13", "Ward 13", city);
        geometry.saveCentroid(state.id(), new PlaceCentroid(15.9129, 79.7400, null));
        geometry.saveCentroid(city.id(), new PlaceCentroid(16.5062, 80.6480, 15_000));
        geometry.saveCentroid(ward12.id(), new PlaceCentroid(16.5100, 80.6300, 1_500));
        geometry.saveCentroid(ward13.id(), new PlaceCentroid(16.5300, 80.6600, 1_500));
    }

    private Location place(LocationType type, String code, String name, Location parent) {
        return locations.insert(new Location(null, "IN", type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    private FranchiseView openActive(String tenant, String ownerEmail, Location where) {
        FranchiseView opened = franchises.create(tenant, "admin-1", new CreateFranchiseCommand(
                List.of(new ApplicationTerms(RIDE, 5, new BigDecimal("1000")).withLocation(where.id())), null, ownerEmail, "Owner", "9999"));
        db.jdbc().getJdbcTemplate().update("update franchise set onboarding_status = 'ONBOARDED' where id = ?", opened.unitId());
        return opened;
    }

    @Test
    void thePointFindsTheDeepestPlaceWithItsPathUnderTheOrganizationsCity() {
        cityOfOrganization.put(A, city.id());

        LocatedPlace found = locator.locate(A, IN_WARD_12[0], IN_WARD_12[1], null).orElseThrow();

        assertThat(found.locationId()).isEqualTo(ward12.id());
        assertThat(found.type()).isEqualTo(LocationType.WARD);
        assertThat(found.name()).isEqualTo("Ward 12");
        assertThat(found.path()).hasSize(4).startsWith(ward12.id(), city.id());
        // A point in the city but in no ward: the city itself.
        assertThat(locator.locate(A, IN_CITY_ONLY[0], IN_CITY_ONLY[1], null)).map(LocatedPlace::locationId).contains(city.id());
    }

    @Test
    void withoutACityTheCentresAloneFindThePlaceAndAFarPointFindsNothing() {
        assertThat(locator.locate(B, IN_WARD_12[0], IN_WARD_12[1], null)).map(LocatedPlace::locationId).contains(ward12.id());
        assertThat(locator.locate(B, FAR_AWAY[0], FAR_AWAY[1], null)).isEmpty();
        // A stale city link (unknown place) is ignored rather than trusted.
        cityOfOrganization.put(B, "no-such-place");
        assertThat(locator.locate(B, IN_WARD_12[0], IN_WARD_12[1], null)).map(LocatedPlace::locationId).contains(ward12.id());
    }

    @Test
    void aSwitchedOffWardIsSkippedAndThePointFallsToItsCity() {
        db.jdbc().getJdbcTemplate().update("update location set active = false where id = ?", ward12.id());

        assertThat(locator.locate(A, IN_WARD_12[0], IN_WARD_12[1], city.id())).map(LocatedPlace::locationId).contains(city.id());
    }

    @Test
    void aWardFranchiseIsFoundFromAPickupPointInsideItAndTheCityFranchiseElsewhere() {
        FranchiseView wardFranchise = openActive(A, "ward@x.co", ward12);

        CoveringFranchise operator = operators.operatorOf(A, RIDE, city.id(), IN_WARD_12[0], IN_WARD_12[1]).orElseThrow();
        assertThat(operator.franchiseId()).isEqualTo(wardFranchise.unitId());
        assertThat(operator.heldLocationId()).isEqualTo(ward12.id());
        // The city alone (the old request) never reaches a franchise below it.
        assertThat(operators.operatorOf(A, RIDE, city.id())).isEmpty();
        // Ward 13 has no franchise: nobody operates there.
        assertThat(operators.operatorOf(A, RIDE, city.id(), 16.5301, 80.6601)).isEmpty();
    }

    @Test
    void aCityFranchiseIsTheFallbackForAPointInNoWardFranchise() {
        FranchiseView cityFranchise = openActive(A, "city@x.co", city);

        assertThat(operators.operatorOf(A, RIDE, city.id(), IN_WARD_12[0], IN_WARD_12[1]))
                .map(CoveringFranchise::franchiseId).contains(cityFranchise.unitId());
        assertThat(operators.operatorOf(A, RIDE, city.id(), IN_CITY_ONLY[0], IN_CITY_ONLY[1]))
                .map(CoveringFranchise::heldLocationId).contains(city.id());
        // A city not linked to a place in Config: the point alone still finds the franchise.
        assertThat(operators.operatorOf(A, RIDE, null, IN_CITY_ONLY[0], IN_CITY_ONLY[1]))
                .map(CoveringFranchise::franchiseId).contains(cityFranchise.unitId());
    }

    @Test
    void anOnboardingWardFranchiseIsSkippedAndTheSaleFallsToTheCityFranchise() {
        FranchiseView cityFranchise = openActive(A, "city@x.co", city);
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'CLOSED' where id = ?", cityFranchise.unitId());
        FranchiseView ward = franchises.create(A, "admin-1", new CreateFranchiseCommand(
                List.of(new ApplicationTerms(RIDE, 5, new BigDecimal("1000")).withLocation(ward12.id())), null, "ward@x.co", "Owner", "9999"));

        assertThat(ward.onboardingStatus()).isEqualTo("ONBOARDING");
        assertThat(operators.operatorOf(A, RIDE, city.id(), IN_WARD_12[0], IN_WARD_12[1])).isEmpty();
    }

    @Test
    void anotherOrganizationNeverReachesTheFranchiseFromTheSamePoint() {
        openActive(A, "ward@x.co", ward12);
        cityOfOrganization.put(B, city.id());

        assertThat(operators.operatorOf(B, RIDE, city.id(), IN_WARD_12[0], IN_WARD_12[1])).isEmpty();
        assertThat(operators.operatorOf(B, RIDE, null, IN_WARD_12[0], IN_WARD_12[1])).isEmpty();
    }

    @Test
    void aHalfPointOrAPointOffEarthIsRefused() {
        assertThatThrownBy(() -> operators.operatorOf(A, RIDE, city.id(), 16.5, null)).isInstanceOf(FranchiseException.class)
                .hasMessage("Give both lat and lng, or neither");
        assertThatThrownBy(() -> operators.operatorOf(A, RIDE, null, null, null)).hasMessageStartingWith("Place is required");
        assertThatThrownBy(() -> locator.locate(A, 91, 80, null)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void centresAreStoredAndReadBackPerPlace() {
        Map<String, PlaceCentroid> stored = geometry.centroids(List.of(ward12.id(), city.id(), "no-such-place"));

        assertThat(stored).containsOnlyKeys(ward12.id(), city.id());
        assertThat(stored.get(ward12.id())).isEqualTo(new PlaceCentroid(16.51, 80.63, 1_500));
        assertThat(geometry.centroids(List.of())).isEmpty();
        assertThatThrownBy(() -> geometry.saveCentroid("no-such-place", new PlaceCentroid(1, 1, null)))
                .isInstanceOf(FranchiseException.class);
    }
}
