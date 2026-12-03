package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchiseService;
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
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * Which franchise operates a sale, on a real PostgreSQL: the active franchise holding the sale's place or the nearest place
 * above it, for the same organization and application; nobody for an uncovered, unknown or switched-off place.
 */
class SaleOperatorOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "RIDE";
    private static final String MATRI = "MATRIMONY";

    private PostgresTestDatabase db;
    private FranchiseService franchises;
    private JdbcLocationStore locations;
    private SaleOperatorService operators;
    private Location state;
    private Location district;
    private Location town;
    private Location otherDistrictTown;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        JdbcFranchiseStore store = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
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
        franchises = new FranchiseService(store, new FakeUamAccess(), new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), quiet, new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations);
        operators = new SaleOperatorService(new JdbcPlaceCoverage(db.jdbc()), locations);
        state = place(LocationType.STATE, "AP", "Andhra Pradesh", null);
        district = place(LocationType.DISTRICT, "AP-KR", "Krishna", state);
        town = place(LocationType.TOWN, "NZ-AP-KR", "Nuzvid", district);
        Location otherDistrict = place(LocationType.DISTRICT, "AP-GU", "Guntur", state);
        otherDistrictTown = place(LocationType.TOWN, "TN-AP-GU", "Tenali", otherDistrict);
    }

    private Location place(LocationType type, String code, String name, Location parent) {
        return locations.insert(new Location(null, "IN", type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    /** Opens the franchise and activates it (the onboarding checklist is out of scope here), so it receives sales. */
    private FranchiseView open(String tenant, String ownerEmail, String app, Location where) {
        FranchiseView opened = openOnly(tenant, ownerEmail, app, where);
        db.jdbc().getJdbcTemplate().update("update franchise set onboarding_status = 'ONBOARDED' where id = ?", opened.unitId());
        return opened;
    }

    /** Opens the franchise only: it stays ONBOARDING until activated. */
    private FranchiseView openOnly(String tenant, String ownerEmail, String app, Location where) {
        return franchises.create(tenant, "admin-1", new CreateFranchiseCommand(
                List.of(new ApplicationTerms(app, 5, new BigDecimal("100000")).withLocation(where.id())), null, ownerEmail, "Owner", "9999"));
    }

    @Test
    void aFranchiseStillOnboardingReceivesNoSaleUntilItIsActivated() {
        FranchiseView krishna = openOnly(A, "o@x.co", RIDE, district);
        assertThat(krishna.onboardingStatus()).isEqualTo("ONBOARDING");

        assertThat(operators.operatorOf(A, RIDE, town.id())).isEmpty();

        // Activated: resolved at once, no cache to wait for.
        db.jdbc().getJdbcTemplate().update("update franchise set onboarding_status = 'ONBOARDED' where id = ?", krishna.unitId());
        assertThat(operators.operatorOf(A, RIDE, town.id())).map(CoveringFranchise::franchiseId).contains(krishna.unitId());
    }

    @Test
    void aSaleInATownIsOperatedByTheFranchiseHoldingItsDistrict() {
        FranchiseView krishna = open(A, "o@x.co", RIDE, district);

        CoveringFranchise operator = operators.operatorOf(A, RIDE, town.id()).orElseThrow();

        assertThat(operator.franchiseId()).isEqualTo(krishna.unitId());
        assertThat(operator.code()).isEqualTo(krishna.code());
        assertThat(operator.heldLocationId()).isEqualTo(district.id());
        assertThat(operators.operatorOf(A, RIDE, district.id())).map(CoveringFranchise::franchiseId).contains(krishna.unitId());
    }

    @Test
    void theNearestHolderWinsWhenTheFranchiseHoldsThePlaceItself() {
        FranchiseView nuzvid = open(A, "o@x.co", RIDE, town);

        assertThat(operators.operatorOf(A, RIDE, town.id())).map(CoveringFranchise::heldLocationId).contains(town.id());
        assertThat(operators.operatorOf(A, RIDE, town.id())).map(CoveringFranchise::franchiseId).contains(nuzvid.unitId());
    }

    @Test
    void aPlaceAboveOrBesideTheHeldOneIsNotCovered() {
        open(A, "o@x.co", RIDE, district);

        assertThat(operators.operatorOf(A, RIDE, state.id())).isEmpty();
        assertThat(operators.operatorOf(A, RIDE, otherDistrictTown.id())).isEmpty();
    }

    @Test
    void coverageIsPerOrganizationAndPerApplication() {
        open(A, "o@x.co", RIDE, district);

        assertThat(operators.operatorOf(B, RIDE, town.id())).isEmpty();
        assertThat(operators.operatorOf(A, MATRI, town.id())).isEmpty();
        assertThat(operators.operatorOf(A, "ride", town.id())).isPresent();
    }

    @Test
    void aSuspendedOrClosedFranchiseCoversNothing() {
        FranchiseView krishna = open(A, "o@x.co", RIDE, district);
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'SUSPENDED' where id = ?", krishna.unitId());

        assertThat(operators.operatorOf(A, RIDE, town.id())).isEmpty();
    }

    @Test
    void anUnknownOrSwitchedOffPlaceIsCoveredByNobody() {
        open(A, "o@x.co", RIDE, district);

        assertThat(operators.operatorOf(A, RIDE, "no-such-place")).isEmpty();
        db.jdbc().getJdbcTemplate().update("update location set active = false where id = ?", district.id());
        assertThat(operators.operatorOf(A, RIDE, town.id())).isEmpty();
    }

    @Test
    void organizationApplicationAndPlaceAreRequired() {
        assertThatThrownBy(() -> operators.operatorOf(" ", RIDE, town.id())).isInstanceOf(FranchiseException.class)
                .hasMessage("Organization is required");
        assertThatThrownBy(() -> operators.operatorOf(A, null, town.id())).hasMessage("Application is required");
        assertThatThrownBy(() -> operators.operatorOf(A, RIDE, "")).hasMessageStartingWith("Place is required");
    }
}
