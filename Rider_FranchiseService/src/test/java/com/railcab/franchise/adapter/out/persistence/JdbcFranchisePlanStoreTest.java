package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.support.PostgresTestDatabase;

/** The plan store on a real PostgreSQL: what is kept, how scopes are told apart, and that organizations stay apart. */
class JdbcFranchisePlanStoreTest {
    private static final String A = "org-a";
    private static final String B = "org-b";

    private JdbcFranchisePlanStore store;
    private JdbcLocationStore locations;
    private Location ap;
    private Location ts;
    private Location krishna;
    private Location vizag;

    @BeforeEach
    void setUp() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        store = new JdbcFranchisePlanStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        ap = place(LocationType.STATE, "AP", "Andhra Pradesh", null);
        ts = place(LocationType.STATE, "TS", "Telangana", null);
        krishna = place(LocationType.DISTRICT, "AP-KR", "Krishna", ap);
        vizag = place(LocationType.CITY, "VIZAG", "Vizag", ap);
    }

    private Location place(LocationType type, String code, String name, Location parent) {
        return locations.insert(new Location(null, "IN", type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    private static FranchisePlan general(String app) {
        return new FranchisePlan(null, app, "", "", "", "", "", 20, new BigDecimal("100000.00"), "INR");
    }

    private static FranchisePlan country(String app, String country) {
        return new FranchisePlan(null, app, country, "Country", "", "", "", 20, new BigDecimal("100000.00"), "INR");
    }

    private static FranchisePlan at(String app, Location place, int limit) {
        return new FranchisePlan(null, app, place.countryCode(), "India", "", "", place.name(), "", limit, new BigDecimal("100000.00"), "INR",
                PlanScope.PLACE, place.id(), place.type(), place.level(), null, null, "", List.of());
    }

    private static FranchisePlan typeDefault(String app, LocationType type, Location under) {
        return new FranchisePlan(null, app, "IN", "India", "", "", "", "", 5, new BigDecimal("500.00"), "INR", PlanScope.TYPE_DEFAULT, null, null,
                null, type, under == null ? null : under.id(), "", List.of());
    }

    @Test
    void aPlanIsSavedWithAnIdAndReadBackWithItsPlace() {
        FranchisePlan saved = store.insert(A, at("MATRIMONY", vizag, 20));

        assertThat(saved.id()).isNotBlank();
        FranchisePlan read = store.find(A, saved.id()).orElseThrow();
        assertThat(read.scope()).isEqualTo(PlanScope.PLACE);
        assertThat(read.locationId()).isEqualTo(vizag.id());
        assertThat(read.locationType()).isEqualTo(LocationType.CITY);
        assertThat(read.locationLevel()).isEqualTo(LocationLevel.URBAN);
        assertThat(store.list(A)).extracting(FranchisePlan::id).containsExactly(saved.id());
    }

    @Test
    void plansAreOrderedByApplicationCountryStateAndCity() {
        store.insert(A, country("RIDE", "IN"));
        store.insert(A, general("MATRIMONY"));
        store.insert(A, country("MATRIMONY", "IN"));

        assertThat(store.list(A)).extracting(p -> p.applicationCode() + "/" + p.countryCode())
                .containsExactly("MATRIMONY/", "MATRIMONY/IN", "RIDE/IN");
    }

    @Test
    void anotherOrganizationNeitherSeesNorChangesAPlanAndThePlaceIsStillShared() {
        FranchisePlan saved = store.insert(A, at("MATRIMONY", vizag, 20));

        assertThat(store.list(B)).isEmpty();
        assertThat(store.search(B, PlanFilter.none(), new Paging.Query(0, 10)).items()).isEmpty();
        assertThat(store.find(B, saved.id())).isEmpty();
        assertThat(store.delete(B, saved.id())).isFalse();
        assertThat(store.update(B, at("RIDE", vizag, 1).withId(saved.id()))).isFalse();
        assertThat(store.find(A, saved.id()).orElseThrow().applicationCode()).isEqualTo("MATRIMONY");
        assertThat(store.existsSameScope(B, at("MATRIMONY", vizag, 1))).isFalse();
        assertThat(store.candidates(B, "MATRIMONY", "IN", List.of(vizag.id()), LocationType.CITY)).isEmpty();
        assertThat(store.insert(B, at("MATRIMONY", vizag, 5)).id()).isNotBlank();
    }

    @Test
    void thereIsOneOwnPlanPerPlacePerApplicationPerOrganization() {
        store.insert(A, at("MATRIMONY", vizag, 20));

        assertThat(store.existsSameScope(A, at("MATRIMONY", vizag, 1))).isTrue();
        assertThat(store.existsSameScope(A, at("RIDE", vizag, 1))).isFalse();
        assertThat(store.existsSameScope(A, at("MATRIMONY", krishna, 1))).isFalse();
        assertThatThrownBy(() -> store.insert(A, at("MATRIMONY", vizag, 5))).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
    }

    @Test
    void thereIsOneTypeDefaultPerApplicationTypeAndParentOrCountry() {
        store.insert(A, typeDefault("MATRIMONY", LocationType.TOWN, krishna));
        store.insert(A, typeDefault("MATRIMONY", LocationType.TOWN, null));
        store.insert(A, typeDefault("MATRIMONY", LocationType.CITY, krishna));
        store.insert(A, typeDefault("RIDE", LocationType.TOWN, krishna));

        assertThat(store.existsSameScope(A, typeDefault("MATRIMONY", LocationType.TOWN, krishna))).isTrue();
        assertThat(store.existsSameScope(A, typeDefault("MATRIMONY", LocationType.TOWN, null))).isTrue();
        assertThat(store.existsSameScope(A, typeDefault("MATRIMONY", LocationType.TOWN, ap))).isFalse();
        assertThat(store.existsSameScope(A, typeDefault("MATRIMONY", LocationType.MUNICIPALITY, krishna))).isFalse();
        assertThatThrownBy(() -> store.insert(A, typeDefault("MATRIMONY", LocationType.TOWN, krishna))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> store.insert(A, typeDefault("MATRIMONY", LocationType.TOWN, null))).isInstanceOf(FranchiseException.class);
        assertThat(store.insert(B, typeDefault("MATRIMONY", LocationType.TOWN, krishna)).id()).isNotBlank();
    }

    @Test
    void thereIsOneGeneralPlanAndOneCountryPlanPerApplication() {
        store.insert(A, general("MATRIMONY"));
        store.insert(A, country("MATRIMONY", "IN"));

        assertThat(store.existsSameScope(A, general("MATRIMONY"))).isTrue();
        assertThat(store.existsSameScope(A, country("MATRIMONY", "IN"))).isTrue();
        assertThat(store.existsSameScope(A, country("MATRIMONY", "US"))).isFalse();
        assertThatThrownBy(() -> store.insert(A, general("MATRIMONY"))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void thePlanBeingChangedDoesNotCountAsAnotherPlanOfTheSameScope() {
        FranchisePlan saved = store.insert(A, at("MATRIMONY", vizag, 20));

        assertThat(store.existsSameScope(A, saved)).isFalse();
    }

    @Test
    void updatingReplacesThePlanAndMovingOntoAnotherPlansPlaceIsAConflict() {
        FranchisePlan first = store.insert(A, at("MATRIMONY", vizag, 20));
        FranchisePlan second = store.insert(A, at("MATRIMONY", ts, 10));

        assertThat(store.update(A, new FranchisePlan(first.id(), "MATRIMONY", "IN", "India", "AP", "AP", "Vizag", "VSP", 30,
                new BigDecimal("2.50"), "USD", PlanScope.PLACE, krishna.id(), krishna.type(), krishna.level(), null, null, "", List.of()))).isTrue();
        FranchisePlan changed = store.find(A, first.id()).orElseThrow();
        assertThat(changed.agentLimit()).isEqualTo(30);
        assertThat(changed.districtCode()).isEqualTo("VSP");
        assertThat(changed.currency()).isEqualTo("USD");
        assertThat(changed.fee()).isEqualByComparingTo("2.50");
        assertThat(changed.locationId()).isEqualTo(krishna.id());
        assertThatThrownBy(() -> store.update(A, at("MATRIMONY", krishna, 1).withId(second.id()))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void deletingRemovesOnlyThatPlan() {
        FranchisePlan first = store.insert(A, country("MATRIMONY", "IN"));
        FranchisePlan second = store.insert(A, country("RIDE", "IN"));

        assertThat(store.delete(A, first.id())).isTrue();
        assertThat(store.delete(A, first.id())).isFalse();
        assertThat(store.list(A)).extracting(FranchisePlan::id).containsExactly(second.id());
    }

    @Test
    void thePlanListIsFilteredByTypeLevelStateDistrictScopeAndTextAndPaged() {
        FranchisePlan inVizag = store.insert(A, at("MATRIMONY", vizag, 20));
        FranchisePlan inKrishna = store.insert(A, at("MATRIMONY", krishna, 20));
        FranchisePlan inTelangana = store.insert(A, at("MATRIMONY", ts, 20));
        FranchisePlan townsInKrishna = store.insert(A, typeDefault("MATRIMONY", LocationType.TOWN, krishna));
        FranchisePlan rideVizag = store.insert(A, at("RIDE", vizag, 5));
        Paging.Query all = new Paging.Query(0, 50);

        assertThat(ids(store.search(A, new PlanFilter("MATRIMONY", null, LocationType.CITY, null, null, null, null), all)))
                .containsExactly(inVizag.id());
        assertThat(ids(store.search(A, new PlanFilter(null, null, null, LocationLevel.REGION, null, null, null), all)))
                .containsExactlyInAnyOrder(inKrishna.id(), inTelangana.id());
        assertThat(ids(store.search(A, new PlanFilter(null, null, null, null, ap.id(), null, null), all)))
                .containsExactlyInAnyOrder(inVizag.id(), inKrishna.id(), townsInKrishna.id(), rideVizag.id());
        assertThat(ids(store.search(A, new PlanFilter(null, null, null, null, null, krishna.id(), null), all)))
                .containsExactlyInAnyOrder(inKrishna.id(), townsInKrishna.id());
        assertThat(ids(store.search(A, new PlanFilter(null, PlanScope.TYPE_DEFAULT, null, null, null, null, null), all)))
                .containsExactly(townsInKrishna.id());
        assertThat(ids(store.search(A, new PlanFilter(null, null, LocationType.TOWN, null, null, null, null), all)))
                .containsExactly(townsInKrishna.id());
        assertThat(ids(store.search(A, new PlanFilter(null, null, null, null, null, null, "telang"), all))).containsExactly(inTelangana.id());
        assertThat(ids(store.search(A, new PlanFilter(null, null, null, null, null, null, "100%"), all))).isEmpty();

        Paging.Result<FranchisePlan> firstPage = store.search(A, PlanFilter.none(), new Paging.Query(0, 2));
        Paging.Result<FranchisePlan> secondPage = store.search(A, PlanFilter.none(), new Paging.Query(1, 2));
        assertThat(firstPage.totalElements()).isEqualTo(5);
        assertThat(firstPage.items()).hasSize(2);
        assertThat(secondPage.items()).hasSize(2);
        assertThat(ids(firstPage)).doesNotContainAnyElementsOf(ids(secondPage));
    }

    @Test
    void candidatesAreThePlansThatCouldApplyToAPlaceAndNothingElse() {
        FranchisePlan general = store.insert(A, general("MATRIMONY"));
        FranchisePlan country = store.insert(A, country("MATRIMONY", "IN"));
        FranchisePlan own = store.insert(A, at("MATRIMONY", vizag, 1));
        FranchisePlan parent = store.insert(A, at("MATRIMONY", ap, 1));
        store.insert(A, at("MATRIMONY", ts, 1));
        FranchisePlan townDefault = store.insert(A, typeDefault("MATRIMONY", LocationType.TOWN, ap));
        store.insert(A, typeDefault("MATRIMONY", LocationType.CITY, ap));
        store.insert(A, at("RIDE", vizag, 1));

        List<FranchisePlan> forTown = store.candidates(A, "MATRIMONY", "IN", List.of(vizag.id(), ap.id()), LocationType.TOWN);
        assertThat(forTown).extracting(FranchisePlan::id).containsExactlyInAnyOrder(general.id(), country.id(), own.id(), parent.id(), townDefault.id());
        assertThat(store.candidates(A, "MATRIMONY", "", List.of(), null)).extracting(FranchisePlan::id).containsExactly(general.id());
    }

    private static List<String> ids(Paging.Result<FranchisePlan> result) {
        return result.items().stream().map(FranchisePlan::id).toList();
    }
}
