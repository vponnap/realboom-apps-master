package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.adapter.out.catalog.ConstantApplicationPlaceRule;
import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.FranchiseStore.ApplicationWithoutPlace;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.onboarding.OnboardingSettings;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * Decision D2 on a real PostgreSQL: a franchise of a location-based application (Best Ride, Royal Food) cannot be opened, given the
 * application, or have its terms changed without a place; other applications still can. The organization's applications without a
 * place are listed for the set-up checklist, per organization only.
 */
class FranchisePlaceRuleOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "BESTRIDE_RIDER_APP";
    private static final String MATRI = "MATRIMONY";

    private PostgresTestDatabase db;
    private JdbcFranchiseStore store;
    private FakeUamAccess uam;
    private FranchiseService service;
    private Location city;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        JdbcLocationStore locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        uam = new FakeUamAccess();
        uam.applications.add(RIDE);
        FranchiseNotifier quiet = new FranchiseNotifier() {
            @Override
            public void welcome(FranchiseWelcome welcome) {
            }

            @Override
            public boolean moreAgentsRequested(MoreAgentsRequest request) {
                return true;
            }
        };
        service = new FranchiseService(store, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), quiet, new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations, null,
                new OnboardingSettings(true), new ConstantApplicationPlaceRule());
        city = locations.insert(new Location(null, "IN", LocationType.STATE, "AP", "Andhra Pradesh", null, true, 0, 0, null, null));
    }

    private FranchiseView open(String tenant, String email, ApplicationTerms... terms) {
        return service.create(tenant, "admin-1", new CreateFranchiseCommand(List.of(terms), null, email, "Owner", "9999"));
    }

    private static ApplicationTerms terms(String app) {
        return new ApplicationTerms(app, 5, new BigDecimal("1000"));
    }

    @Test
    void aLocationBasedApplicationIsRefusedWithoutAPlaceAndNothingIsCreated() {
        assertThatThrownBy(() -> open(A, "o@x.co", terms(RIDE))).isInstanceOfSatisfying(FranchiseException.class, e -> {
            assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID);
            assertThat(e.getMessage()).startsWith(RIDE + " is sold by place").contains("city, town or municipality");
        });
        assertThat(uam.createdLogins).as("no owner login made").isEmpty();
        assertThat(store.listAnyStatus(A)).isEmpty();

        FranchiseView ride = open(A, "o@x.co", terms(RIDE).withLocation(city.id()));
        assertThat(ride.application(RIDE)).hasValueSatisfying(app -> assertThat(app.locationId()).isEqualTo(city.id()));
    }

    @Test
    void anApplicationWithNoLocationDimensionStillOpensWithoutAPlace() {
        FranchiseView matri = open(A, "o@x.co", terms(MATRI));

        assertThat(matri.application(MATRI)).hasValueSatisfying(app -> assertThat(app.locationId()).isNull());
    }

    @Test
    void addingOrChangingALocationBasedApplicationNeedsAPlace() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI));
        assertThatThrownBy(() -> service.addApplication(A, "admin-1", franchise.unitId(), terms(RIDE)))
                .isInstanceOf(FranchiseException.class).hasMessageStartingWith(RIDE + " is sold by place");

        // A ride application opened before the rule (no place): its terms change only once it is given one.
        store.addApplication(A, franchise.unitId(), RIDE, 5, new BigDecimal("1000"), "INR");
        assertThatThrownBy(() -> service.updateApplication(A, franchise.unitId(), new ApplicationTerms(RIDE, 6, new BigDecimal("1000"))))
                .hasMessageStartingWith(RIDE + " is sold by place");
        FranchiseView placed = service.updateApplication(A, franchise.unitId(), new ApplicationTerms(RIDE, 6, new BigDecimal("1000")).withLocation(city.id()));
        assertThat(placed.application(RIDE)).hasValueSatisfying(app -> {
            assertThat(app.locationId()).isEqualTo(city.id());
            assertThat(app.agentLimit()).isEqualTo(6);
        });
        // Once placed, a change without naming the place keeps it.
        assertThat(service.updateApplication(A, franchise.unitId(), new ApplicationTerms(RIDE, 7, new BigDecimal("1000")))
                .application(RIDE)).hasValueSatisfying(app -> assertThat(app.locationId()).isEqualTo(city.id()));
    }

    @Test
    void applicationsWithoutAPlaceAreListedPerOrganizationAndClosedFranchisesAreLeftOut() {
        FranchiseView a1 = open(A, "a1@x.co", terms(MATRI));
        store.addApplication(A, a1.unitId(), RIDE, 5, BigDecimal.TEN, "INR");
        FranchiseView a2 = open(A, "a2@x.co", terms(MATRI));
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'CLOSED' where id = ?", a2.unitId());
        open(A, "a3@x.co", terms(RIDE).withLocation(city.id()));
        open(B, "b1@x.co", terms(MATRI));

        List<ApplicationWithoutPlace> listed = store.applicationsWithoutPlace(A, 10);

        assertThat(listed).extracting(ApplicationWithoutPlace::franchiseId).containsOnly(a1.unitId());
        assertThat(listed).extracting(ApplicationWithoutPlace::applicationCode).containsExactly(RIDE, MATRI);
        assertThat(listed).allSatisfy(row -> assertThat(row.franchiseStatus()).isEqualTo("ACTIVE"));
        assertThat(store.applicationsWithoutPlace(A, 1)).hasSize(1);
        assertThat(store.applicationsWithoutPlace(B, 10)).singleElement().satisfies(row -> assertThat(row.franchiseCode()).isNotBlank());
        assertThat(store.applicationsWithoutPlace("org-c", 10)).isEmpty();
    }

    @Test
    void theConstantRuleNamesBestRideAndRoyalFoodOnly() {
        ConstantApplicationPlaceRule rule = new ConstantApplicationPlaceRule();

        assertThat(rule.isLocationBased(" bestride_rider_app ")).isTrue();
        assertThat(rule.isLocationBased("FOOD_DELIVER_APP")).isTrue();
        assertThat(rule.isLocationBased(MATRI)).isFalse();
        assertThat(rule.isLocationBased(null)).isFalse();
    }
}
