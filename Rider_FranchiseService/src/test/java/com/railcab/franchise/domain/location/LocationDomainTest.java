package com.railcab.franchise.domain.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;

/** The place types and their levels, the parent rules, cycles, codes and the shapes of a place. */
class LocationDomainTest {

    @Test
    void everyTypeIsInTheLevelTheProductOwnerChose() {
        assertThat(LocationType.STATE.level()).isEqualTo(LocationLevel.REGION);
        assertThat(LocationType.DISTRICT.level()).isEqualTo(LocationLevel.REGION);
        assertThat(List.of(LocationType.CITY, LocationType.MUNICIPALITY, LocationType.TOWN)).allMatch(t -> t.level() == LocationLevel.URBAN);
        assertThat(List.of(LocationType.WARD, LocationType.MANDAL, LocationType.VILLAGE)).allMatch(t -> t.level() == LocationLevel.LOCAL);
        assertThat(Arrays.stream(LocationLevel.values()).map(LocationLevel::number)).containsExactly(1, 2, 3);
        assertThat(LocationType.values()).hasSize(8);
    }

    @Test
    void everyAllowedParentHasALowerRankSoAChainCanNeverLoop() {
        for (LocationType type : LocationType.values()) {
            assertThat(type.allowedParents()).allMatch(parent -> parent.rank() < type.rank());
            assertThat(type.hasAncestorType(type)).isFalse();
        }
    }

    @Test
    void parentRulesFollowTheAgreedHierarchy() {
        assertThat(LocationType.STATE.allowedParents()).isEmpty();
        assertThat(LocationType.DISTRICT.allowedParents()).containsExactly(LocationType.STATE);
        assertThat(LocationType.CITY.acceptsParent(LocationType.DISTRICT)).isTrue();
        assertThat(LocationType.TOWN.acceptsParent(LocationType.STATE)).isTrue();
        assertThat(LocationType.MUNICIPALITY.acceptsParent(LocationType.CITY)).isFalse();
        assertThat(LocationType.WARD.acceptsParent(LocationType.CITY)).isTrue();
        assertThat(LocationType.WARD.acceptsParent(LocationType.STATE)).isFalse();
        assertThat(LocationType.MANDAL.acceptsParent(LocationType.DISTRICT)).isTrue();
        assertThat(LocationType.VILLAGE.acceptsParent(LocationType.MANDAL)).isTrue();
        assertThat(LocationType.VILLAGE.acceptsParent(LocationType.WARD)).isFalse();
        assertThat(LocationType.VILLAGE.hasAncestorType(LocationType.STATE)).isTrue();
        assertThat(LocationType.STATE.hasAncestorType(LocationType.DISTRICT)).isFalse();
        assertThat(LocationType.TOWN.hasAncestorType(LocationType.VILLAGE)).isFalse();
    }

    @Test
    void theDeepestChainStaysWithinTheStoresAncestorJoins() {
        int deepest = 0;
        for (LocationType type : LocationType.values()) {
            deepest = Math.max(deepest, depth(type));
        }
        assertThat(deepest).isEqualTo(4).isLessThanOrEqualTo(LocationConstants.MAX_DEPTH);
    }

    private static int depth(LocationType type) {
        return 1 + type.allowedParents().stream().mapToInt(LocationDomainTest::depth).max().orElse(0);
    }

    @Test
    void aTypeIsParsedIgnoringCaseAndUnknownOnesAreEmpty() {
        assertThat(LocationType.parse(" town ")).contains(LocationType.TOWN);
        assertThat(LocationType.parse("planet")).isEmpty();
        assertThat(LocationType.parse(" ")).isEmpty();
        assertThat(LocationType.parse(null)).isEmpty();
    }

    @Test
    void checkParentRefusesAWrongTypeAndAnotherCountryButAcceptsNoParent() {
        LocationRules.checkParent(LocationType.CITY, "IN", null, null);
        LocationRules.checkParent(LocationType.CITY, "IN", LocationType.DISTRICT, "in");
        assertThatThrownBy(() -> LocationRules.checkParent(LocationType.CITY, "IN", LocationType.VILLAGE, "IN"))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("CITY cannot be under a VILLAGE");
        assertThatThrownBy(() -> LocationRules.checkParent(LocationType.STATE, "IN", LocationType.STATE, "IN"))
                .hasMessageContaining("none (it sits directly under the country)");
        assertThatThrownBy(() -> LocationRules.checkParent(LocationType.CITY, "IN", LocationType.STATE, "US")).hasMessageContaining("same country");
    }

    @Test
    void aPlaceCannotBePlacedUnderItselfOrItsOwnDescendants() {
        Location self = new Location("a", "IN", LocationType.DISTRICT, "D", "D", null, true, 0, 0, null, null);
        Location other = new Location("b", "IN", LocationType.STATE, "S", "S", null, true, 0, 0, null, null);
        LocationRules.checkNoCycle("a", List.of(other));
        LocationRules.checkNoCycle(null, List.of(self));
        assertThatThrownBy(() -> LocationRules.checkNoCycle("a", List.of(self, other))).hasMessageContaining("under itself");
        assertThatThrownBy(() -> LocationRules.checkNoCycle("b", List.of(self, other))).hasMessageContaining("under itself");
    }

    @Test
    void theFieldsAreCheckedAndTidied() {
        assertThat(LocationRules.country(" in ")).isEqualTo("IN");
        assertThat(LocationRules.type("village")).isEqualTo(LocationType.VILLAGE);
        assertThat(LocationRules.code("  KA-01 ")).isEqualTo("KA-01");
        assertThat(LocationRules.name(" Hyderabad ")).isEqualTo("Hyderabad");
        assertThat(LocationRules.sortOrder(null)).isZero();
        assertThat(LocationRules.sortOrder(7)).isEqualTo(7);
        assertThatThrownBy(() -> LocationRules.country("IND")).hasMessageContaining("two-letter");
        assertThatThrownBy(() -> LocationRules.country(null)).hasMessageContaining("two-letter");
        assertThatThrownBy(() -> LocationRules.type("planet")).hasMessageContaining("must be one of");
        assertThatThrownBy(() -> LocationRules.code(" ")).hasMessageContaining("code is required");
        assertThatThrownBy(() -> LocationRules.code("x".repeat(41))).hasMessageContaining("at most 40");
        assertThatThrownBy(() -> LocationRules.code("a\tb")).hasMessageContaining("control");
        assertThatThrownBy(() -> LocationRules.name(null)).hasMessageContaining("name is required");
        assertThatThrownBy(() -> LocationRules.name("x".repeat(201))).hasMessageContaining("at most 200");
        assertThatThrownBy(() -> LocationRules.name("a\nb")).hasMessageContaining("control");
        assertThatThrownBy(() -> LocationRules.sortOrder(-1)).hasMessageContaining("display order");
        assertThatThrownBy(() -> LocationRules.sortOrder(LocationConstants.MAX_SORT_ORDER + 1)).hasMessageContaining("display order");
    }

    @Test
    void legacyCodesAgreeWithTheMigrationsRules() {
        assertThat(LocationCodes.state(" ap ")).isEqualTo("AP");
        assertThat(LocationCodes.state(null)).isEmpty();
        assertThat(LocationCodes.district("ap", " 101 ")).isEqualTo("AP-101");
        assertThat(LocationCodes.district("", "vsp")).isEqualTo("VSP");
        assertThat(LocationCodes.city(" Port Blair! ", "an")).isEqualTo("PORT-BLAIR-AN");
        assertThat(LocationCodes.city("Vizag", "")).isEqualTo("VIZAG");
        assertThat(LocationCodes.city(null, "")).startsWith("X").hasSize(12);
        assertThat(LocationCodes.city("విశాఖ", "AP")).startsWith("X").endsWith("-AP");
        assertThat(LocationCodes.city("x".repeat(60), "")).hasSize(LocationConstants.MAX_CODE_LENGTH);
    }

    @Test
    void aLocationKnowsItsLevelAndParent() {
        LocationRef state = new LocationRef("s", LocationType.STATE, "AP", "Andhra");
        Location city = new Location("c", "IN", LocationType.CITY, "V", "Vizag", state, true, 0, 0, null, null);
        assertThat(city.level()).isEqualTo(LocationLevel.URBAN);
        assertThat(city.parentId()).isEqualTo("s");
        assertThat(LocationRef.of(city)).isEqualTo(new LocationRef("c", LocationType.CITY, LocationLevel.URBAN, "V", "Vizag"));
        assertThat(new Location("s", "IN", LocationType.STATE, "AP", "A", null, true, 0, 0, null, null).parentId()).isNull();
        assertThat(LocationFilter.none().usable()).isFalse();
    }
}
