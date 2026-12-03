package com.railcab.franchise.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationType;

/** Scopes, their precedence, the edit policy, paging and enum parsing. */
class RuleScopeTest {

    @Test
    void eachLevelNeedsItsOwnPartsAndNothingElse() {
        assertThat(RuleScope.platform()).isEqualTo(new RuleScope(ScopeLevel.PLATFORM, "", "", ""));
        assertThat(RuleScope.ofVertical(" ride ").vertical()).isEqualTo("RIDE");
        assertThat(RuleScope.ofCity("blr", "ride").cityCode()).isEqualTo("BLR");
        assertThat(RuleScope.ofFranchise("f1", null).vertical()).isEmpty();
        assertThat(RuleScope.ofFranchise("f1", "food").vertical()).isEqualTo("FOOD");

        assertThatThrownBy(() -> new RuleScope(null, null, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLATFORM, null, null, "RIDE")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.VERTICAL, null, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.VERTICAL, "f1", null, "RIDE")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.CITY_VERTICAL, null, null, "RIDE")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.FRANCHISE, null, null, "RIDE")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.FRANCHISE, "f1", "BLR", "RIDE")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void precedenceIsFranchiseThenCityThenVerticalThenPlatformAndSkipsMissingInputs() {
        assertThat(RuleScope.precedence("f1", "blr", "ride")).containsExactly(RuleScope.ofFranchise("f1", "RIDE"), RuleScope.ofFranchise("f1", null),
                RuleScope.ofCity("BLR", "RIDE"), RuleScope.ofVertical("RIDE"), RuleScope.platform());
        assertThat(RuleScope.precedence(null, "blr", "ride")).containsExactly(RuleScope.ofCity("BLR", "RIDE"), RuleScope.ofVertical("RIDE"),
                RuleScope.platform());
        assertThat(RuleScope.precedence("f1", null, null)).containsExactly(RuleScope.ofFranchise("f1", null), RuleScope.platform());
        assertThat(RuleScope.precedence(" ", "", null)).containsExactly(RuleScope.platform());
        assertThat(RuleScope.precedence(null, "blr", null)).containsExactly(RuleScope.platform());
    }

    @Test
    void aPlaceTypeScopeNeedsATypeAndAVerticalAndNoFranchiseOrCityAndIsTheOnlyLevelWithATypeOrCountry() {
        RuleScope scope = RuleScope.ofPlaceType(LocationType.CITY, " in ", "ride");
        assertThat(scope.level()).isEqualTo(ScopeLevel.PLACE_TYPE_VERTICAL);
        assertThat(scope.countryCode()).isEqualTo("IN");
        assertThat(scope.vertical()).isEqualTo("RIDE");
        assertThat(RuleScope.ofPlaceType(LocationType.TOWN, null, "ride").countryCode()).isEmpty();

        assertThatThrownBy(() -> RuleScope.ofPlaceType(null, null, "RIDE")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RuleScope.ofPlaceType(LocationType.CITY, null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RuleScope.ofPlaceType(LocationType.CITY, "INDIA", "RIDE")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLACE_TYPE_VERTICAL, "f1", null, "RIDE", LocationType.CITY, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLACE_TYPE_VERTICAL, null, "BLR", "RIDE", LocationType.CITY, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.VERTICAL, null, null, "RIDE", LocationType.CITY, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new RuleScope(ScopeLevel.PLATFORM, null, null, null, null, "IN")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void thePlaceTypeTierComesBetweenTheCityAndTheVerticalAndTheCountryBeforeEveryCountry() {
        assertThat(RuleScope.precedence("f1", "blr", "ride", LocationType.CITY, "in")).containsExactly(RuleScope.ofFranchise("f1", "RIDE"),
                RuleScope.ofFranchise("f1", null), RuleScope.ofCity("BLR", "RIDE"), RuleScope.ofPlaceType(LocationType.CITY, "IN", "RIDE"),
                RuleScope.ofPlaceType(LocationType.CITY, null, "RIDE"), RuleScope.ofVertical("RIDE"), RuleScope.platform());
        assertThat(RuleScope.precedence(null, null, "ride", LocationType.WARD, " ")).containsExactly(RuleScope.ofPlaceType(LocationType.WARD, null, "RIDE"),
                RuleScope.ofVertical("RIDE"), RuleScope.platform());
    }

    @Test
    void withoutAPlaceTypeOrAVerticalThePrecedenceIsExactlyTheOldOne() {
        assertThat(RuleScope.precedence("f1", "blr", "ride", null, "IN")).isEqualTo(RuleScope.precedence("f1", "blr", "ride"));
        assertThat(RuleScope.precedence("f1", null, null, LocationType.CITY, "IN")).isEqualTo(RuleScope.precedence("f1", null, null));
        assertThat(RuleScope.precedence("f1", "blr", "ride")).noneMatch(s -> s.level() == ScopeLevel.PLACE_TYPE_VERTICAL);
    }

    @Test
    void theResolverReturnsTheFirstScopeThatHasARuleAndSaysWhichOne() {
        List<RuleScope> candidates = RuleScope.precedence("f1", "blr", "ride");

        var onlyVertical = ScopeResolver.<String>resolve(candidates, s -> s.level() == ScopeLevel.VERTICAL ? Optional.of("v") : Optional.empty());
        var cityAndVertical = ScopeResolver.<String>resolve(candidates,
                s -> s.level() == ScopeLevel.VERTICAL || s.level() == ScopeLevel.CITY_VERTICAL ? Optional.of(s.level().name()) : Optional.empty());
        var none = ScopeResolver.<String>resolve(candidates, s -> Optional.empty());

        assertThat(onlyVertical).get().extracting(ScopeResolver.Resolved::scope).isEqualTo(RuleScope.ofVertical("RIDE"));
        assertThat(cityAndVertical).get().extracting(ScopeResolver.Resolved::rule).isEqualTo("CITY_VERTICAL");
        assertThat(none).isEmpty();
    }

    @Test
    void aRuleThatHasNotStartedIsEditableOneInForceCanOnlyBeClosedAndOneThatEndedIsFixed() {
        LocalDate today = LocalDate.parse("2026-06-15");
        LocalDate past = LocalDate.parse("2026-01-01");
        LocalDate future = LocalDate.parse("2026-09-01");

        EditPolicy.check(today, future, null, false, future.plusDays(3), null);
        assertThatThrownBy(() -> EditPolicy.check(today, future, null, false, past, null)).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("past");

        EditPolicy.check(today, past, null, true, past, today);
        EditPolicy.check(today, past, null, true, past, null);
        assertThatThrownBy(() -> EditPolicy.check(today, past, null, false, past, null)).isInstanceOf(FranchiseException.class)
                .satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
        assertThatThrownBy(() -> EditPolicy.check(today, past, null, true, past.plusDays(1), null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> EditPolicy.check(today, past, null, true, past, today.minusDays(1))).isInstanceOf(FranchiseException.class)
                .satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> EditPolicy.check(today, past, today.minusDays(1), true, past, today.minusDays(1))).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("ended");
    }

    @Test
    void aPeriodNeedsAStartAndNoEarlierEnd() {
        EditPolicy.requireValidPeriod(LocalDate.parse("2026-01-01"), null);
        EditPolicy.requireValidPeriod(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-01"));
        assertThatThrownBy(() -> EditPolicy.requireValidPeriod(null, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> EditPolicy.requireValidPeriod(LocalDate.parse("2026-01-02"), LocalDate.parse("2026-01-01"))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void pagingIsBroughtIntoRange() {
        assertThat(new Paging.Query(-3, 0)).isEqualTo(new Paging.Query(0, Paging.DEFAULT_SIZE));
        assertThat(new Paging.Query(2, 1000).size()).isEqualTo(Paging.MAX_SIZE);
        assertThat(new Paging.Query(3, 10).offset()).isEqualTo(30);
        Paging.Result<Integer> mapped = new Paging.Result<>(List.of(1, 2), 0, 20, 2).map(i -> i * 10);
        assertThat(mapped.items()).containsExactly(10, 20);
        assertThat(mapped.totalElements()).isEqualTo(2);
    }

    @Test
    void enumsAreReadCaseInsensitivelyAndTypoIsAnError() {
        assertThat(EnumParser.parse(ScopeLevel.class, " vertical ", "scopeLevel")).isEqualTo(ScopeLevel.VERTICAL);
        assertThat(EnumParser.parseOrNull(ScopeLevel.class, " ", "scopeLevel")).isNull();
        assertThat(EnumParser.parseOrNull(ScopeLevel.class, null, "scopeLevel")).isNull();
        assertThatThrownBy(() -> EnumParser.parse(ScopeLevel.class, "galaxy", "scopeLevel")).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("scopeLevel must be one of");
        assertThatThrownBy(() -> EnumParser.parse(ScopeLevel.class, null, "scopeLevel")).isInstanceOf(FranchiseException.class)
                .hasMessageContaining("required");
        assertThat(ScopeFilter.any().level()).isNull();
    }
}
