package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.LocationUseCase.Command;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.domain.plan.ResolutionRule;
import com.railcab.franchise.domain.plan.ResolvedPlan;

/** Plans by place on a real PostgreSQL: one plan per place, type defaults, inheritance, resolution, the audit trail and organization isolation. */
class PlanLocationsOnPostgresTest extends LocationTestSupport {

    private Location ap;
    private Location krishna;
    private Location nuzvid;
    private Location vizagCity;
    private Location muni;

    @BeforeEach
    void places() {
        ap = place("STATE", "AP", "Andhra Pradesh", null);
        krishna = place("DISTRICT", "AP-KR", "Krishna", ap);
        nuzvid = place("TOWN", "NUZVID", "Nuzvid", krishna);
        vizagCity = place("CITY", "VZG", "Vizag", krishna);
        muni = place("MUNICIPALITY", "MCH", "Machilipatnam", krishna);
    }

    @Test
    void aPlaceHasOneOwnPlanPerApplicationPerOrganizationAndTheResponseShowsItsPath() {
        FranchisePlan plan = planAt(A, "MATRIMONY", nuzvid, 12);

        assertThat(plan.scope()).isEqualTo(PlanScope.PLACE);
        assertThat(plan.locationId()).isEqualTo(nuzvid.id());
        assertThat(plan.locationType()).isEqualTo(LocationType.TOWN);
        assertThat(plan.locationLevel()).isEqualTo(LocationLevel.URBAN);
        assertThat(plan.chain()).extracting(r -> r.name()).containsExactly("Andhra Pradesh", "Krishna", "Nuzvid");
        // The first release's fields stay filled for the older screen.
        assertThat(plan.countryCode()).isEqualTo("IN");
        assertThat(plan.stateCode()).isEqualTo("AP");
        assertThat(plan.stateName()).isEqualTo("Andhra Pradesh");
        assertThat(plan.districtCode()).isEqualTo("KR");
        assertThat(plan.districtName()).isEqualTo("Krishna");
        assertThat(plan.city()).isEqualTo("Nuzvid");
        assertThat(audit.last().action()).isEqualTo("FRANCHISE_PLAN_CREATED");
        assertThat(audit.last().after()).isEqualTo(plan);

        assertThatThrownBy(() -> planAt(A, "matrimony", nuzvid, 1)).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThat(planAt(A, "RIDE", nuzvid, 1).id()).isNotBlank();
        assertThat(planAt(B, "MATRIMONY", nuzvid, 1).id()).isNotBlank();
    }

    @Test
    void aRenamedPlaceShowsItsNewNameOnEveryPlan() {
        FranchisePlan plan = planAt(A, "MATRIMONY", nuzvid, 12);
        locationService.update(A, ADMIN, krishna.id(), new Command(null, null, null, "Krishna District", null, null, null, 0L));

        FranchisePlan listed = planService.plans(A).plans().get(0);

        assertThat(listed.id()).isEqualTo(plan.id());
        assertThat(listed.districtName()).isEqualTo("Krishna District");
        assertThat(listed.chain()).extracting(r -> r.name()).contains("Krishna District");
    }

    @Test
    void cityTownAndMunicipalityUnderTheSameDistrictGetDifferentPricesFromTypeDefaults() {
        typeDefault(A, "MATRIMONY", "CITY", krishna, 50, "50000");
        typeDefault(A, "MATRIMONY", "TOWN", krishna, 20, "20000");
        typeDefault(A, "MATRIMONY", "MUNICIPALITY", krishna, 30, "30000");

        ResolvedPlan city = planService.resolve(A, "MATRIMONY", vizagCity.id());
        ResolvedPlan town = planService.resolve(A, "MATRIMONY", nuzvid.id());
        ResolvedPlan municipality = planService.resolve(A, "MATRIMONY", muni.id());

        assertThat(city.plan().fee()).isEqualByComparingTo("50000");
        assertThat(town.plan().fee()).isEqualByComparingTo("20000");
        assertThat(municipality.plan().fee()).isEqualByComparingTo("30000");
        assertThat(town.rule()).isEqualTo(ResolutionRule.TYPE_DEFAULT);
        assertThat(town.source().id()).isEqualTo(krishna.id());
        assertThat(town.plan().scope()).isEqualTo(PlanScope.TYPE_DEFAULT);
        assertThat(town.plan().scopeType()).isEqualTo(LocationType.TOWN);
        assertThat(town.plan().chain()).extracting(r -> r.code()).containsExactly("AP", "AP-KR");
        assertThat(town.place()).extracting(r -> r.code()).containsExactly("AP", "AP-KR", "NUZVID");
        assertThat(town.inherited()).isTrue();
    }

    @Test
    void anOwnPlanOverridesTheTypeDefaultForThatPlaceOnly() {
        typeDefault(A, "MATRIMONY", "TOWN", krishna, 20, "20000");
        Location other = place("TOWN", "TWO", "Other town", krishna);
        FranchisePlan own = planAt(A, "MATRIMONY", nuzvid, 99);

        ResolvedPlan nuzvidPlan = planService.resolve(A, "MATRIMONY", nuzvid.id());
        ResolvedPlan otherPlan = planService.resolve(A, "MATRIMONY", other.id());

        assertThat(nuzvidPlan.rule()).isEqualTo(ResolutionRule.OWN);
        assertThat(nuzvidPlan.plan().id()).isEqualTo(own.id());
        assertThat(nuzvidPlan.inherited()).isFalse();
        assertThat(otherPlan.rule()).isEqualTo(ResolutionRule.TYPE_DEFAULT);
        assertThat(otherPlan.plan().agentLimit()).isEqualTo(20);
    }

    @Test
    void theResolutionWalksFromTheNearestTypeDefaultToTheParentsPlanTheCountryAndTheGeneralPlan() {
        FranchisePlan general = general(A, "MATRIMONY", 1);
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).rule()).isEqualTo(ResolutionRule.GENERAL);
        assertThat(planService.resolve(A, "MATRIMONY", null).plan().id()).isEqualTo(general.id());

        FranchisePlan country = planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "India", null, null, null, null, 2, BigDecimal.ONE, null));
        ResolvedPlan fromCountry = planService.resolve(A, "MATRIMONY", nuzvid.id());
        assertThat(fromCountry.plan().id()).isEqualTo(country.id());
        assertThat(fromCountry.rule()).isEqualTo(ResolutionRule.PARENT);
        assertThat(fromCountry.source()).isNull();

        FranchisePlan statePlan = planAt(A, "MATRIMONY", ap, 3);
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).plan().id()).isEqualTo(statePlan.id());
        FranchisePlan districtPlan = planAt(A, "MATRIMONY", krishna, 4);
        ResolvedPlan fromDistrict = planService.resolve(A, "MATRIMONY", nuzvid.id());
        assertThat(fromDistrict.plan().id()).isEqualTo(districtPlan.id());
        assertThat(fromDistrict.source().id()).isEqualTo(krishna.id());
        assertThat(fromDistrict.rule()).isEqualTo(ResolutionRule.PARENT);

        FranchisePlan countryWideTowns = typeDefault(A, "MATRIMONY", "TOWN", null, 5, "5");
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).plan().id()).isEqualTo(countryWideTowns.id());
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).source()).isNull();
        // The country-wide default is for towns only; a city still inherits from its district.
        assertThat(planService.resolve(A, "MATRIMONY", vizagCity.id()).plan().id()).isEqualTo(districtPlan.id());
        FranchisePlan townsInState = typeDefault(A, "MATRIMONY", "TOWN", ap, 6, "6");
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).plan().id()).isEqualTo(townsInState.id());
        FranchisePlan townsInDistrict = typeDefault(A, "MATRIMONY", "TOWN", krishna, 7, "7");
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).plan().id()).isEqualTo(townsInDistrict.id());
        FranchisePlan own = planAt(A, "MATRIMONY", nuzvid, 8);
        assertThat(planService.resolve(A, "MATRIMONY", nuzvid.id()).plan().id()).isEqualTo(own.id());
    }

    @Test
    void resolutionOnlyUsesTheCallersPlansAndTheRequestedApplication() {
        planAt(B, "MATRIMONY", nuzvid, 77);
        general(B, "MATRIMONY", 78);
        planAt(A, "RIDE", nuzvid, 5);

        assertThatThrownBy(() -> planService.resolve(A, "MATRIMONY", nuzvid.id())).extracting(e -> ((FranchiseException) e).kind())
                .isEqualTo(Kind.NOT_FOUND);
        assertThat(planService.resolve(B, "MATRIMONY", nuzvid.id()).plan().agentLimit()).isEqualTo(77);
        assertThat(planService.resolve(A, "ride", nuzvid.id()).plan().agentLimit()).isEqualTo(5);
    }

    @Test
    void anotherOrganizationNeverSeesOrChangesPlansEvenThoughThePlacesAreShared() {
        FranchisePlan mine = planAt(A, "MATRIMONY", nuzvid, 12);
        FranchisePlan td = typeDefault(A, "MATRIMONY", "CITY", krishna, 3, "3");

        assertThat(planService.plans(B).plans()).isEmpty();
        assertThat(planService.search(B, PlanFilter.none(), new Paging.Query(0, 50)).plans()).isEmpty();
        assertThat(planService.search(B, new PlanFilter(null, null, null, null, ap.id(), null, null), new Paging.Query(0, 50)).totalElements()).isZero();
        assertThatThrownBy(() -> planService.update(B, ADMIN, mine.id(), new PlanCommand("MATRIMONY", null, null, null, null, null, null, 1,
                BigDecimal.ONE, null, nuzvid.id(), null, null))).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThatThrownBy(() -> planService.delete(B, ADMIN, td.id())).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(planService.plans(A).plans()).extracting(FranchisePlan::id).containsExactlyInAnyOrder(mine.id(), td.id());
        // B can have its own plan for the very same place, and A's stays untouched.
        planAt(B, "MATRIMONY", nuzvid, 1);
        assertThat(planService.plans(A).plans()).filteredOn(p -> p.id().equals(mine.id())).singleElement().satisfies(p -> assertThat(p.agentLimit()).isEqualTo(12));
        // A location change made by anybody cannot expose A's plan to B.
        locationService.update(B, "b-admin", nuzvid.id(), new Command(null, null, null, "Renamed by B", null, null, null, 0L));
        assertThat(planService.plans(B).plans()).extracting(FranchisePlan::agentLimit).containsExactly(1);
    }

    @Test
    void aTypeDefaultIsUniquePerApplicationTypeAndParentOrCountry() {
        typeDefault(A, "MATRIMONY", "TOWN", krishna, 20, "1");
        typeDefault(A, "MATRIMONY", "TOWN", ap, 20, "1");
        typeDefault(A, "MATRIMONY", "TOWN", null, 20, "1");
        typeDefault(A, "RIDE", "TOWN", krishna, 20, "1");

        assertThatThrownBy(() -> typeDefault(A, "matrimony", "town", krishna, 1, "1")).extracting(e -> ((FranchiseException) e).kind())
                .isEqualTo(Kind.CONFLICT);
        assertThatThrownBy(() -> typeDefault(A, "MATRIMONY", "TOWN", null, 1, "1")).extracting(e -> ((FranchiseException) e).kind())
                .isEqualTo(Kind.CONFLICT);
        assertThat(typeDefault(B, "MATRIMONY", "TOWN", krishna, 1, "1").id()).isNotBlank();
    }

    @Test
    void aTypeDefaultIsCheckedForItsTypeParentAndCountry() {
        assertThatThrownBy(() -> typeDefault(A, "MATRIMONY", "PLANET", krishna, 1, "1")).hasMessageContaining("Unknown place type");
        assertThatThrownBy(() -> typeDefault(A, "MATRIMONY", "STATE", krishna, 1, "1")).hasMessageContaining("STATE type default cannot be under a DISTRICT");
        assertThatThrownBy(() -> typeDefault(A, "MATRIMONY", "DISTRICT", nuzvid, 1, "1")).hasMessageContaining("cannot be under a TOWN");
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", null, null, null, null, null, null, 1, BigDecimal.ONE, null,
                null, "TOWN", null))).hasMessageContaining("needs the country");
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "US", null, null, null, null, null, 1, BigDecimal.ONE, null,
                null, "TOWN", krishna.id()))).hasMessageContaining("does not match");
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", null, null, null, null, null, 1, BigDecimal.ONE, null,
                nuzvid.id(), "TOWN", krishna.id()))).hasMessageContaining("no place of its own");
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", null, null, null, null, null, 1, BigDecimal.ONE, null,
                null, "TOWN", "missing"))).hasMessageContaining("Unknown place");
    }

    @Test
    void aPlanForAnUnknownInactiveOrWrongCountryPlaceIsRefused() {
        locationService.setActive(A, ADMIN, muni.id(), false, null);
        Location off = place("DISTRICT", "OFFD", "Off district", ap);
        Location child = place("TOWN", "OFFT", "Off town", off);
        locationService.setActive(A, ADMIN, off.id(), false, null);

        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", null, null, null, null, null, null, 1, BigDecimal.ONE, null,
                "missing", null, null))).hasMessageContaining("Unknown place");
        assertThatThrownBy(() -> planAt(A, "MATRIMONY", muni, 1)).hasMessageContaining("is not active");
        assertThatThrownBy(() -> planAt(A, "MATRIMONY", child, 1)).hasMessageContaining("is not active");
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "US", null, null, null, null, null, 1, BigDecimal.ONE, null,
                nuzvid.id(), null, null))).hasMessageContaining("does not match");
        Location us = locationService.create(A, ADMIN, new Command("US", "STATE", "TX", "Texas", null, null, null, null));
        assertThatThrownBy(() -> planAt(A, "MATRIMONY", us, 1)).hasMessageContaining("these countries only: IN");
    }

    @Test
    void deactivatedPlacesAreNotResolvedAndHideTheirChildren() {
        planAt(A, "MATRIMONY", krishna, 4);
        general(A, "MATRIMONY", 1);
        // The district is used by a plan, so it cannot be deactivated; a place with no plan can.
        assertThatThrownBy(() -> locationService.setActive(A, ADMIN, krishna.id(), false, null)).extracting(e -> ((FranchiseException) e).kind())
                .isEqualTo(Kind.CONFLICT);
        locationService.setActive(A, ADMIN, muni.id(), false, null);
        locationService.setActive(A, ADMIN, nuzvid.id(), false, null);

        assertThatThrownBy(() -> planService.resolve(A, "MATRIMONY", muni.id())).hasMessageContaining("not active");
        assertThatThrownBy(() -> planService.resolve(A, "MATRIMONY", "missing")).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(planService.resolve(A, "MATRIMONY", vizagCity.id()).rule()).isEqualTo(ResolutionRule.PARENT);

        Location other = place("STATE", "TS", "Telangana", null);
        Location district = place("DISTRICT", "TS-D", "D", other);
        Location town = place("TOWN", "TS-T", "T", district);
        locationService.setActive(A, ADMIN, district.id(), false, null);
        assertThatThrownBy(() -> planService.resolve(A, "MATRIMONY", town.id())).hasMessageContaining("not active");
    }

    @Test
    void aPlanCanBeMovedToAnotherScopeAndTheChangeIsAuditedWithBeforeAndAfter() {
        FranchisePlan plan = planAt(A, "MATRIMONY", nuzvid, 12);

        FranchisePlan changed = planService.update(A, ADMIN, plan.id(), new PlanCommand("MATRIMONY", "IN", null, null, null, null, null, 30,
                new BigDecimal("9.5"), "USD", null, "TOWN", krishna.id()));

        assertThat(changed.id()).isEqualTo(plan.id());
        assertThat(changed.scope()).isEqualTo(PlanScope.TYPE_DEFAULT);
        assertThat(changed.locationId()).isNull();
        assertThat(changed.fee()).isEqualByComparingTo("9.50");
        assertThat(changed.currency()).isEqualTo("USD");
        assertThat(audit.last().action()).isEqualTo("FRANCHISE_PLAN_UPDATED");
        assertThat(audit.last().before()).isInstanceOf(FranchisePlan.class);
        assertThat(((FranchisePlan) audit.last().before()).locationId()).isEqualTo(nuzvid.id());
        assertThat(audit.last().after()).isEqualTo(changed);
        assertThat(audit.last().subjectId()).isEqualTo(plan.id());

        planService.delete(A, ADMIN, plan.id());
        assertThat(audit.last().action()).isEqualTo("FRANCHISE_PLAN_DELETED");
        assertThat(audit.last().after()).isNull();
        assertThat(planService.plans(A).plans()).isEmpty();
        // The place is free again, so it can be deactivated.
        assertThat(locationService.setActive(A, ADMIN, nuzvid.id(), false, null).active()).isFalse();
    }

    @Test
    void thePlanListIsPagedAndFilteredByPlaceTypeLevelStateDistrictAndText() {
        planAt(A, "MATRIMONY", nuzvid, 1);
        planAt(A, "MATRIMONY", vizagCity, 2);
        planAt(A, "MATRIMONY", krishna, 3);
        typeDefault(A, "MATRIMONY", "MUNICIPALITY", ap, 4, "4");
        general(A, "MATRIMONY", 5);
        Paging.Query all = new Paging.Query(0, 50);

        FranchisePlans byTown = planService.search(A, new PlanFilter(" matrimony ", null, LocationType.TOWN, null, null, null, null), all);
        assertThat(byTown.plans()).extracting(FranchisePlan::agentLimit).containsExactly(1);
        assertThat(byTown.plans().get(0).chain()).hasSize(3);
        assertThat(planService.search(A, new PlanFilter(null, null, null, LocationLevel.URBAN, null, null, null), all).plans())
                .extracting(FranchisePlan::agentLimit).containsExactlyInAnyOrder(1, 2, 4);
        assertThat(planService.search(A, new PlanFilter(null, null, null, null, ap.id(), null, null), all).totalElements()).isEqualTo(4);
        assertThat(planService.search(A, new PlanFilter(null, null, null, null, null, krishna.id(), null), all).totalElements()).isEqualTo(3);
        assertThat(planService.search(A, new PlanFilter(null, null, null, null, null, null, "nuzv"), all).plans()).extracting(FranchisePlan::agentLimit)
                .containsExactly(1);
        FranchisePlans page = planService.search(A, PlanFilter.none(), new Paging.Query(1, 2));
        assertThat(page.plans()).hasSize(2);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.defaultCurrency()).isEqualTo("INR");
        assertThat(page.countries()).containsExactly("IN");
    }

    // ---- the first release's area fields keep working ----------------------------------------------------------------------------

    @Test
    void theOldAreaFieldsStillCreateAPlanAndTheMissingPlacesAreMadeFromThem() {
        FranchisePlan plan = planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "India", "TG", "Telangana", "Hyderabad", "", 10,
                BigDecimal.TEN, null));

        assertThat(plan.scope()).isEqualTo(PlanScope.PLACE);
        assertThat(plan.locationType()).isEqualTo(LocationType.CITY);
        assertThat(plan.stateCode()).isEqualTo("TG");
        assertThat(plan.stateName()).isEqualTo("Telangana");
        assertThat(plan.city()).isEqualTo("Hyderabad");
        assertThat(plan.chain()).extracting(r -> r.type()).containsExactly(LocationType.STATE, LocationType.CITY);
        Location city = locationStore.findByKey(new com.railcab.franchise.domain.location.LocationStore.Key("IN", LocationType.CITY, "HYDERABAD-TG")).orElseThrow();
        assertThat(city.parent().code()).isEqualTo("TG");
        assertThat(audit.actions()).contains("LOCATION_CREATED");

        // The same text again finds the same places, so it is the same plan scope.
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "in", "India", "tg", "Telangana", " HYDERABAD ", "", 1,
                BigDecimal.ONE, null))).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        // Another application reuses the places.
        planService.create(A, ADMIN, new PlanCommand("RIDE", "IN", "India", "TG", "Telangana", "Hyderabad", "", 1, BigDecimal.ONE, null));
        assertThat(locationService.search(com.railcab.franchise.domain.location.LocationFilter.none(), new Paging.Query(0, 50)).items()
                .stream().filter(l -> l.code().startsWith("HYDERABAD")).count()).isEqualTo(1);
    }

    @Test
    void theOldStateOnlyDistrictAndCountryAndGeneralPlansMapToTheirScopes() {
        FranchisePlan state = planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "India", "KA", "Karnataka", "", "", 1, BigDecimal.ONE, null));
        FranchisePlan district = planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "India", "KA", "Karnataka", "Bengaluru Urban", "559", 1,
                BigDecimal.ONE, null));
        FranchisePlan country = planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "India", "", "", "", "", 1, BigDecimal.ONE, null));
        FranchisePlan general = planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "", "", "", "", "", "", 1, BigDecimal.ONE, null));

        assertThat(state.locationType()).isEqualTo(LocationType.STATE);
        assertThat(state.city()).isEmpty();
        assertThat(district.locationType()).isEqualTo(LocationType.DISTRICT);
        assertThat(district.districtCode()).isEqualTo("559");
        assertThat(district.city()).isEqualTo("Bengaluru Urban");
        assertThat(district.chain()).extracting(r -> r.code()).containsExactly("KA", "KA-559");
        assertThat(country.scope()).isEqualTo(PlanScope.COUNTRY);
        assertThat(general.scope()).isEqualTo(PlanScope.GENERAL);
        assertThat(general.countryCode()).isEmpty();
        assertThat(planService.resolve(A, "MATRIMONY", district.locationId()).rule()).isEqualTo(ResolutionRule.OWN);
        // Only one general plan and one country plan per application.
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "", "", "", "", "", "", 1, BigDecimal.ONE, null)))
                .hasMessageContaining("already exists");
        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "", "", "", "", "", 1, BigDecimal.ONE, null)))
                .hasMessageContaining("already exists");
    }

    @Test
    void anOldAreaNamingAnInactivePlaceIsRefused() {
        Location tg = place("STATE", "TG", "Telangana", null);
        locationService.setActive(A, ADMIN, tg.id(), false, null);

        assertThatThrownBy(() -> planService.create(A, ADMIN, new PlanCommand("MATRIMONY", "IN", "India", "TG", "Telangana", "", "", 1, BigDecimal.ONE, null)))
                .hasMessageContaining("is not active");
    }

    private FranchisePlan general(String tenant, String app, int agents) {
        return planService.create(tenant, ADMIN, new PlanCommand(app, "", "", "", "", "", "", agents, BigDecimal.ONE, null));
    }

    @Test
    void theListOfPlansKeepsTheFirstReleasesShape() {
        planAt(A, "MATRIMONY", nuzvid, 1);
        general(A, "MATRIMONY", 2);

        FranchisePlans plans = planService.plans(A);

        assertThat(plans.plans()).hasSize(2);
        assertThat(plans.totalElements()).isEqualTo(2);
        assertThat(plans.plans()).extracting(FranchisePlan::scope).containsExactlyInAnyOrder(PlanScope.PLACE, PlanScope.GENERAL);
        assertThat(List.copyOf(plans.countries())).containsExactly("IN");
    }
}
