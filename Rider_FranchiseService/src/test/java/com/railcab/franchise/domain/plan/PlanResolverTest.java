package com.railcab.franchise.domain.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationType;

/** Which plan a place gets, most specific first: own, type default (nearest parent, then country), parent, country, general. */
class PlanResolverTest {

    private static Location place(String id, LocationType type) {
        return new Location(id, "IN", type, id.toUpperCase(), id, null, true, 0, 0, null, null);
    }

    private final Location state = place("ap", LocationType.STATE);
    private final Location district = place("krishna", LocationType.DISTRICT);
    private final Location town = place("nuzvid", LocationType.TOWN);
    private final List<Location> chain = List.of(town, district, state);

    private static FranchisePlan own(String id, Location place) {
        return new FranchisePlan(id, "APP", "IN", "", "", "", "", "", 1, BigDecimal.ONE, "INR", PlanScope.PLACE, place.id(), place.type(),
                place.level(), null, null, "", List.of());
    }

    private static FranchisePlan typeDefault(String id, LocationType type, Location under) {
        return new FranchisePlan(id, "APP", "IN", "", "", "", "", "", 1, BigDecimal.ONE, "INR", PlanScope.TYPE_DEFAULT, null, null, null, type,
                under == null ? null : under.id(), "", List.of());
    }

    private static FranchisePlan country() {
        return new FranchisePlan("country", "APP", "IN", "", "", "", "", 1, BigDecimal.ONE, "INR");
    }

    private static FranchisePlan general() {
        return new FranchisePlan("general", "APP", "", "", "", "", "", 1, BigDecimal.ONE, "INR");
    }

    private ResolvedPlan resolve(FranchisePlan... plans) {
        return PlanResolver.resolve(chain, List.of(plans)).orElseThrow();
    }

    @Test
    void thePlacesOwnPlanWinsOverEverything() {
        ResolvedPlan r = resolve(general(), country(), own("state", state), own("district", district), typeDefault("td", LocationType.TOWN, district),
                own("own", town));

        assertThat(r.plan().id()).isEqualTo("own");
        assertThat(r.rule()).isEqualTo(ResolutionRule.OWN);
        assertThat(r.source().id()).isEqualTo("nuzvid");
        assertThat(r.inherited()).isFalse();
        assertThat(r.place()).extracting(p -> p.id()).containsExactly("ap", "krishna", "nuzvid");
    }

    @Test
    void aTypeDefaultOfThePlacesTypeBeatsAParentsOwnPlan() {
        ResolvedPlan r = resolve(general(), own("district", district), typeDefault("towns", LocationType.TOWN, district));

        assertThat(r.plan().id()).isEqualTo("towns");
        assertThat(r.rule()).isEqualTo(ResolutionRule.TYPE_DEFAULT);
        assertThat(r.source().id()).isEqualTo("krishna");
        assertThat(r.inherited()).isTrue();
    }

    @Test
    void theNearestParentsTypeDefaultIsChosenBeforeTheOneHigherUpAndBeforeTheCountrys() {
        assertThat(resolve(typeDefault("country", LocationType.TOWN, null), typeDefault("state", LocationType.TOWN, state),
                typeDefault("district", LocationType.TOWN, district)).plan().id()).isEqualTo("district");
        assertThat(resolve(typeDefault("country", LocationType.TOWN, null), typeDefault("state", LocationType.TOWN, state)).plan().id())
                .isEqualTo("state");
        ResolvedPlan r = resolve(typeDefault("country", LocationType.TOWN, null), own("state", state));
        assertThat(r.plan().id()).isEqualTo("country");
        assertThat(r.source()).isNull();
        assertThat(r.rule()).isEqualTo(ResolutionRule.TYPE_DEFAULT);
    }

    @Test
    void aTypeDefaultForAnotherTypeDoesNotApply() {
        ResolvedPlan r = resolve(typeDefault("cities", LocationType.CITY, district), typeDefault("municipalities", LocationType.MUNICIPALITY, null),
                own("district", district));

        assertThat(r.plan().id()).isEqualTo("district");
        assertThat(r.rule()).isEqualTo(ResolutionRule.PARENT);
    }

    @Test
    void withoutADefaultThePlaceInheritsFromTheNearestParentThatHasAPlan() {
        ResolvedPlan fromDistrict = resolve(general(), country(), own("state", state), own("district", district));
        assertThat(fromDistrict.plan().id()).isEqualTo("district");
        assertThat(fromDistrict.rule()).isEqualTo(ResolutionRule.PARENT);
        assertThat(fromDistrict.source().id()).isEqualTo("krishna");

        assertThat(resolve(general(), country(), own("state", state)).source().id()).isEqualTo("ap");
    }

    @Test
    void thenTheCountrysPlanThenTheGeneralPlan() {
        ResolvedPlan fromCountry = resolve(general(), country());
        assertThat(fromCountry.plan().id()).isEqualTo("country");
        assertThat(fromCountry.rule()).isEqualTo(ResolutionRule.PARENT);
        assertThat(fromCountry.source()).isNull();

        ResolvedPlan fromGeneral = resolve(general());
        assertThat(fromGeneral.rule()).isEqualTo(ResolutionRule.GENERAL);
        assertThat(fromGeneral.plan().id()).isEqualTo("general");
    }

    @Test
    void aCountryPlanOfAnotherCountryAndAPlanOfAnUnrelatedPlaceAreIgnored() {
        FranchisePlan us = new FranchisePlan("us", "APP", "US", "", "", "", "", 1, BigDecimal.ONE, "USD");
        List<FranchisePlan> candidates = new ArrayList<>(List.of(us, own("elsewhere", place("ts", LocationType.STATE)), general()));

        ResolvedPlan r = PlanResolver.resolve(chain, candidates).orElseThrow();

        assertThat(r.plan().id()).isEqualTo("general");
    }

    @Test
    void withNoPlaceOnlyTheGeneralPlanCanMatchAndNothingMatchesWithoutOne() {
        assertThat(PlanResolver.resolve(List.of(), List.of(country(), general())).orElseThrow().plan().id()).isEqualTo("general");
        assertThat(PlanResolver.resolve(List.of(), List.of(general())).orElseThrow().place()).isEmpty();
        assertThat(PlanResolver.resolve(chain, List.of(country().withId("c"))).orElseThrow().plan().id()).isEqualTo("c");
        assertThat(PlanResolver.resolve(chain, List.of())).isEmpty();
    }

    @Test
    void cityTownAndMunicipalityUnderTheSameDistrictCanHaveDifferentPlans() {
        Location city = place("c1", LocationType.CITY);
        Location municipality = place("m1", LocationType.MUNICIPALITY);
        List<FranchisePlan> defaults = List.of(typeDefault("cities", LocationType.CITY, district), typeDefault("towns", LocationType.TOWN, district),
                typeDefault("municipalities", LocationType.MUNICIPALITY, district));

        assertThat(PlanResolver.resolve(List.of(city, district, state), defaults).orElseThrow().plan().id()).isEqualTo("cities");
        assertThat(PlanResolver.resolve(List.of(town, district, state), defaults).orElseThrow().plan().id()).isEqualTo("towns");
        assertThat(PlanResolver.resolve(List.of(municipality, district, state), defaults).orElseThrow().plan().id()).isEqualTo("municipalities");
    }
}
