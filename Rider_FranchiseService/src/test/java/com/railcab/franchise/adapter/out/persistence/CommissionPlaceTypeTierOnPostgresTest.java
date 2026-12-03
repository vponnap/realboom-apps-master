package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionLedgerService;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.FeeScheduleService;
import com.railcab.franchise.application.FeeScheduleUseCase;
import com.railcab.franchise.application.FranchisePlaceLookup;
import com.railcab.franchise.application.RuleResolveService;
import com.railcab.franchise.application.RuleResolveUseCase.Kind;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.commission.CommissionTierSettings;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.commission.PlaceTypeTierMode;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;
import com.railcab.franchise.domain.rule.ScopeLevel;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * Commission plans per place type on a real PostgreSQL: storing and versioning, organization isolation, the precedence of the
 * place-type tier, and the three modes of the ledger (OFF, SHADOW and ON).
 */
class CommissionPlaceTypeTierOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String ADMIN = "admin-1";
    private static final String RIDE = "RIDE";
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private JdbcFranchiseStore franchiseStore;
    private JdbcLocationStore locationStore;
    private JdbcCommissionPlanStore planStore;
    private JdbcLedgerStore ledgerStore;
    private CommissionPlanService plans;
    private RuleResolver resolver;
    private FranchisePlaceLookup places;
    private Location district;
    private Location city;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        var clock = PostgresTestDatabase.CLOCK;
        franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        locationStore = new JdbcLocationStore(db.jdbc(), db.transaction(), clock);
        planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        ledgerStore = new JdbcLedgerStore(db.jdbc());
        plans = new CommissionPlanService(planStore, franchiseStore, TestSettings.core(), mock(AuditRecorder.class), clock);
        resolver = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock), planStore,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock), new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock));
        places = new FranchisePlaceLookup(franchiseStore, locationStore);
        Location state = place("IN", LocationType.STATE, "TG", null);
        district = place("IN", LocationType.DISTRICT, "TG-HYD", state);
        city = place("IN", LocationType.CITY, "HYD", district);
        franchiseStore.insert(A, "f1", "RBM-00001", "owner-1");
        franchiseStore.addApplication(A, "f1", RIDE, 5, BigDecimal.TEN, "INR", city.id());
        franchiseStore.insert(B, "f2", "RBM-00001", "owner-2");
    }

    private Location place(String country, LocationType type, String code, Location parent) {
        return locationStore.insert(new Location(null, country, type, code, code, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    private static PlanLine[] lines(int ownerBp) {
        return new PlanLine[] {new PlanLine(CommissionParty.PLATFORM, 10000 - ownerBp), new PlanLine(CommissionParty.OWNER, ownerBp)};
    }

    private CommissionPlanUseCase.Command command(RuleScope scope, LocalDate from, LocalDate to, int ownerBp, Long version) {
        return new CommissionPlanUseCase.Command(scope, from, to, GstTreatment.INCLUSIVE, null, null, null, null, null, null, null,
                List.of(lines(ownerBp)), version);
    }

    private CommissionPlanStore.Stored create(String tenant, RuleScope scope, int ownerBp) {
        return plans.create(tenant, ADMIN, command(scope, TODAY.minusDays(100), null, ownerBp, null));
    }

    private CommissionLedgerService ledger(PlaceTypeTierMode mode, FranchisePlaceLookup lookup) {
        return new CommissionLedgerService(resolver, ledgerStore, franchiseStore, db.transaction(), PostgresTestDatabase.CLOCK, TestSettings.core(),
                new CommissionTierSettings(mode), lookup);
    }

    private BigDecimal ownerShare(String eventId) {
        return ledgerStore.entriesOfEvent(A, eventId).stream().filter(e -> e.party() == CommissionParty.OWNER).map(LedgerEntry::amount).findFirst()
                .orElseThrow();
    }

    private String post(CommissionLedgerService service, String eventId, String vertical) {
        service.post(new PostCommand(A, "f1", eventId, "SUBSCRIPTION", vertical, new BigDecimal("100"), "INR", TODAY, Map.of(CommissionParty.OWNER, "owner-1"), 0));
        return ledgerStore.entriesOfEvent(A, eventId).get(0).planId();
    }

    private String planOf(PlaceTypeTierMode mode, PlaceKey place) {
        return resolver.commissionPlan(A, "f1", null, RIDE, TODAY, place, mode).applied().orElseThrow().rule().id();
    }

    private RuleResolveService resolve(PlaceTypeTierMode mode) {
        return new RuleResolveService(resolver, PostgresTestDatabase.CLOCK, new CommissionTierSettings(mode), places);
    }

    // ---- storing ----

    @Test
    void aPlaceTypePlanIsStoredWithItsTypeAndCountryAndVersionedPerTypeAndCountry() {
        CommissionPlanStore.Stored anyCountry = create(A, RuleScope.ofPlaceType(LocationType.CITY, null, RIDE), 4000);
        CommissionPlanStore.Stored india = create(A, RuleScope.ofPlaceType(LocationType.CITY, "in", RIDE), 5000);
        CommissionPlanStore.Stored districtPlan = create(A, RuleScope.ofPlaceType(LocationType.DISTRICT, null, RIDE), 6000);

        assertThat(india.plan().scope()).isEqualTo(RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE));
        assertThat(india.plan().scope().level()).isEqualTo(ScopeLevel.PLACE_TYPE_VERTICAL);
        assertThat(anyCountry.plan().scope().countryCode()).isEmpty();
        assertThat(List.of(anyCountry.plan().version(), india.plan().version(), districtPlan.plan().version())).containsOnly(1);
        assertThat(planStore.find(A, india.plan().id())).get().extracting(s -> s.plan().scope()).isEqualTo(india.plan().scope());

        // once the first plan has ended, a new plan for the same type and country is its next version
        plans.update(A, ADMIN, india.plan().id(), command(null, TODAY.minusDays(100), TODAY, 5000, india.version()));
        CommissionPlanStore.Stored next = plans.create(A, ADMIN, command(india.plan().scope(), TODAY.plusDays(1), null, 5500, null));
        assertThat(next.plan().version()).isEqualTo(2);
    }

    @Test
    void twoPlansOfTheSameTypeAndCountryCannotOverlapButOtherTypesAndCountriesCan() {
        create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 4000);

        assertThatThrownBy(() -> create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 4500)).isInstanceOf(FranchiseException.class)
                .satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
        create(A, RuleScope.ofPlaceType(LocationType.CITY, "US", RIDE), 4500);
        create(A, RuleScope.ofPlaceType(LocationType.CITY, null, RIDE), 4500);
        create(A, RuleScope.ofPlaceType(LocationType.TOWN, "IN", RIDE), 4500);
        create(A, RuleScope.ofVertical(RIDE), 4500);
    }

    @Test
    void anotherOrganizationNeverSeesOrIsHeldBackByThePlaceTypePlansOfThisOne() {
        CommissionPlanStore.Stored mine = create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 4000);
        CommissionPlanStore.Stored theirs = create(B, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 9000);

        assertThat(theirs.plan().version()).isEqualTo(1);
        assertThat(planStore.find(B, mine.plan().id())).isEmpty();
        assertThat(planStore.findEffective(B, mine.plan().scope(), TODAY)).get().extracting(CommissionPlan::id).isEqualTo(theirs.plan().id());
        assertThat(plans.list(B, new ScopeFilter(ScopeLevel.PLACE_TYPE_VERTICAL, null, null, null, null), new Paging.Query(0, 10)).items())
                .extracting(s -> s.plan().id()).containsExactly(theirs.plan().id());
        assertThat(resolver.commissionPlan("org-c", "f1", null, RIDE, TODAY, new PlaceKey(LocationType.CITY, "IN"), PlaceTypeTierMode.ON).applied()).isEmpty();
        assertThat(resolver.commissionPlan(A, "f1", null, RIDE, TODAY, new PlaceKey(LocationType.CITY, "IN"), PlaceTypeTierMode.ON).applied())
                .get().extracting(r -> r.rule().id()).isEqualTo(mine.plan().id());
    }

    @Test
    void onlyCommissionPlansCanBeSetPerPlaceType() {
        var fees = new FeeScheduleService(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK), franchiseStore, TestSettings.core(),
                new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), mock(AuditRecorder.class), PostgresTestDatabase.CLOCK);
        var terms = new FeeTermsDraft(FeeValueType.FIXED, BigDecimal.TEN, null, null, null, null, GstTreatment.INCLUSIVE, null);

        assertThatThrownBy(() -> fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.ofPlaceType(LocationType.CITY, null, RIDE), terms, null, null,
                null, TODAY, null, null))).isInstanceOf(FranchiseException.class).hasMessageContaining("Only commission plans");
    }

    // ---- precedence ----

    @Test
    void theTierSitsBetweenTheCityAndTheVerticalPlanAndPrefersTheCountryOverEveryCountry() {
        PlaceKey cityInIndia = new PlaceKey(LocationType.CITY, "IN");
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);

        assertThat(planOf(PlaceTypeTierMode.ON, cityInIndia)).isEqualTo(vertical.plan().id());

        CommissionPlanStore.Stored anyCountry = create(A, RuleScope.ofPlaceType(LocationType.CITY, null, RIDE), 4000);
        assertThat(planOf(PlaceTypeTierMode.ON, cityInIndia)).isEqualTo(anyCountry.plan().id());

        CommissionPlanStore.Stored india = create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 5000);
        assertThat(planOf(PlaceTypeTierMode.ON, cityInIndia)).isEqualTo(india.plan().id());
        assertThat(planOf(PlaceTypeTierMode.ON, new PlaceKey(LocationType.CITY, "US"))).isEqualTo(anyCountry.plan().id());
        assertThat(planOf(PlaceTypeTierMode.ON, new PlaceKey(LocationType.TOWN, "IN"))).isEqualTo(vertical.plan().id());

        CommissionPlanStore.Stored cityPlan = create(A, RuleScope.ofCity("HYD", RIDE), 7000);
        assertThat(resolver.commissionPlan(A, "f1", "HYD", RIDE, TODAY, cityInIndia, PlaceTypeTierMode.ON).applied()).get()
                .extracting(r -> r.rule().id()).isEqualTo(cityPlan.plan().id());

        CommissionPlanStore.Stored own = create(A, RuleScope.ofFranchise("f1", RIDE), 8000);
        assertThat(resolver.commissionPlan(A, "f1", "HYD", RIDE, TODAY, cityInIndia, PlaceTypeTierMode.ON).applied()).get()
                .extracting(r -> r.rule().id()).isEqualTo(own.plan().id());
    }

    @Test
    void aPlanThatHasNotStartedIsNotChosenByTheTier() {
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);
        plans.create(A, ADMIN, command(RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), TODAY.plusDays(5), null, 5000, null));

        assertThat(planOf(PlaceTypeTierMode.ON, new PlaceKey(LocationType.CITY, "IN"))).isEqualTo(vertical.plan().id());
    }

    // ---- modes ----

    @Test
    void offAndAnUnknownPlaceGiveExactlyThePlanFoundWithoutTheTier() {
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);
        create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 5000);
        var cityInIndia = new PlaceKey(LocationType.CITY, "IN");

        var off = resolver.commissionPlan(A, "f1", null, RIDE, TODAY, cityInIndia, PlaceTypeTierMode.OFF);
        var noPlace = resolver.commissionPlan(A, "f1", null, RIDE, TODAY, null, PlaceTypeTierMode.ON);
        var nullMode = resolver.commissionPlan(A, "f1", null, RIDE, TODAY, cityInIndia, null);

        for (var found : List.of(off, noPlace, nullMode)) {
            assertThat(found.applied()).get().extracting(r -> r.rule().id()).isEqualTo(vertical.plan().id());
            assertThat(found.withTier()).isEmpty();
            assertThat(found.differs()).isFalse();
            assertThat(found.tierMatched()).isFalse();
        }
        assertThat(off.mode()).isEqualTo(PlaceTypeTierMode.OFF);
        assertThat(nullMode.mode()).isEqualTo(PlaceTypeTierMode.OFF);
    }

    @Test
    void shadowAppliesTheCurrentPlanAndOnlyReportsWhatTheTierWouldHaveApplied() {
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);
        CommissionPlanStore.Stored tier = create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 5000);

        var shadow = resolver.commissionPlan(A, "f1", null, RIDE, TODAY, new PlaceKey(LocationType.CITY, "IN"), PlaceTypeTierMode.SHADOW);

        assertThat(shadow.applied()).get().extracting(r -> r.rule().id()).isEqualTo(vertical.plan().id());
        assertThat(shadow.withTier()).get().extracting(r -> r.rule().id()).isEqualTo(tier.plan().id());
        assertThat(shadow.differs()).isTrue();
        assertThat(shadow.tierMatched()).isTrue();
    }

    // ---- the ledger ----

    @Test
    void inShadowModeEveryPostedAmountIsExactlyWhatItIsWithTheTierOff() {
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);
        create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 8000);

        String off = post(ledger(PlaceTypeTierMode.OFF, places), "evt-off", RIDE);
        String shadow = post(ledger(PlaceTypeTierMode.SHADOW, places), "evt-shadow", RIDE);
        String old = post(new CommissionLedgerService(resolver, ledgerStore, franchiseStore, db.transaction(), PostgresTestDatabase.CLOCK, TestSettings.core()),
                "evt-old", RIDE);

        assertThat(List.of(off, shadow, old)).containsOnly(vertical.plan().id());
        assertThat(ledgerStore.entriesOfEvent(A, "evt-shadow")).extracting(LedgerEntry::party, LedgerEntry::amount)
                .containsExactlyInAnyOrderElementsOf(ledgerStore.entriesOfEvent(A, "evt-off").stream().map(e -> tuple(e.party(), e.amount())).toList());
        assertThat(ownerShare("evt-shadow")).isEqualByComparingTo(ownerShare("evt-old"));
        assertThat(ownerShare("evt-shadow")).isEqualByComparingTo("25.42");
    }

    @Test
    void onUsesThePlaceTypePlanOfThePlaceOfTheVerticalsApplicationAndRecordsItsPlanId() {
        create(A, RuleScope.ofVertical(RIDE), 3000);
        CommissionPlanStore.Stored tier = create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 8000);

        assertThat(post(ledger(PlaceTypeTierMode.ON, places), "evt-on", RIDE)).isEqualTo(tier.plan().id());
        assertThat(ownerShare("evt-on")).isEqualByComparingTo("67.80");
    }

    @Test
    void eachApplicationFollowsItsOwnPlaceAndAnApplicationWithoutAPlaceKeepsTheCurrentPlan() {
        franchiseStore.addApplication(A, "f1", "FOOD", 5, BigDecimal.TEN, "INR", district.id());
        franchiseStore.addApplication(A, "f1", "MATRIMONY", 5, BigDecimal.TEN, "INR");
        CommissionPlanStore.Stored rideCity = create(A, RuleScope.ofPlaceType(LocationType.CITY, null, RIDE), 8000);
        create(A, RuleScope.ofPlaceType(LocationType.CITY, null, "FOOD"), 7000);
        CommissionPlanStore.Stored foodDistrict = create(A, RuleScope.ofPlaceType(LocationType.DISTRICT, null, "FOOD"), 6000);
        CommissionPlanStore.Stored matrimony = create(A, RuleScope.ofVertical("MATRIMONY"), 2000);
        create(A, RuleScope.ofPlaceType(LocationType.CITY, null, "MATRIMONY"), 9000);
        CommissionLedgerService on = ledger(PlaceTypeTierMode.ON, places);

        assertThat(post(on, "e-ride", RIDE)).isEqualTo(rideCity.plan().id());
        assertThat(post(on, "e-food", "FOOD")).isEqualTo(foodDistrict.plan().id());
        assertThat(post(on, "e-matri", "MATRIMONY")).isEqualTo(matrimony.plan().id());
    }

    @Test
    void aFailureOfTheShadowLookupNeverStopsAPaymentButOnDoesNotHideIt() {
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);
        FranchisePlaceLookup broken = mock(FranchisePlaceLookup.class);
        when(broken.placeOf(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("locations are down"));

        assertThat(post(ledger(PlaceTypeTierMode.SHADOW, broken), "evt-sh", RIDE)).isEqualTo(vertical.plan().id());
        assertThatThrownBy(() -> post(ledger(PlaceTypeTierMode.ON, broken), "evt-on", RIDE)).isInstanceOf(IllegalStateException.class);
        assertThat(ledgerStore.entriesOfEvent(A, "evt-on")).isEmpty();
    }

    // ---- what applies ----

    @Test
    void theResolveEndpointShowsWhichTierMatchedAndInShadowModeWhatTheTierWouldApply() {
        CommissionPlanStore.Stored vertical = create(A, RuleScope.ofVertical(RIDE), 3000);
        CommissionPlanStore.Stored tier = create(A, RuleScope.ofPlaceType(LocationType.CITY, "IN", RIDE), 5000);

        var shadow = resolve(PlaceTypeTierMode.SHADOW).resolve(A, Kind.COMMISSION_PLAN, "f1", null, RIDE, TODAY, null);
        var on = resolve(PlaceTypeTierMode.ON).resolve(A, Kind.COMMISSION_PLAN, "f1", null, RIDE, TODAY, null);
        var off = resolve(PlaceTypeTierMode.OFF).resolve(A, Kind.COMMISSION_PLAN, "f1", null, RIDE, TODAY, new PlaceKey(LocationType.CITY, "IN"));
        var simulated = resolve(PlaceTypeTierMode.ON).resolve(A, Kind.COMMISSION_PLAN, null, null, RIDE, TODAY, new PlaceKey(LocationType.TOWN, "IN"));

        assertThat(shadow.scope().level()).isEqualTo(ScopeLevel.VERTICAL);
        assertThat(((CommissionPlan) shadow.rule()).id()).isEqualTo(vertical.plan().id());
        assertThat(shadow.tierMode()).isEqualTo(PlaceTypeTierMode.SHADOW);
        assertThat(shadow.tierScope().level()).isEqualTo(ScopeLevel.PLACE_TYPE_VERTICAL);
        assertThat(((CommissionPlan) shadow.tierRule()).id()).isEqualTo(tier.plan().id());
        assertThat(on.scope().level()).isEqualTo(ScopeLevel.PLACE_TYPE_VERTICAL);
        assertThat(((CommissionPlan) on.rule()).id()).isEqualTo(tier.plan().id());
        assertThat(off.tierMode()).isNull();
        assertThat(off.scope().level()).isEqualTo(ScopeLevel.VERTICAL);
        assertThat(simulated.scope().level()).isEqualTo(ScopeLevel.VERTICAL);
        assertThat(simulated.tierScope().level()).isEqualTo(ScopeLevel.VERTICAL);
        assertThatThrownBy(() -> resolve(PlaceTypeTierMode.ON).resolve("org-c", Kind.COMMISSION_PLAN, null, null, RIDE, TODAY, null))
                .isInstanceOf(FranchiseException.class);
    }
}
