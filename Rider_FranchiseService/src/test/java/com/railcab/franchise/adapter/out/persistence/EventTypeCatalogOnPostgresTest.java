package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.EventTypeService;
import com.railcab.franchise.application.EventTypeUseCase;
import com.railcab.franchise.application.EventTypeUseCase.Command;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.eventtype.EventType;
import com.railcab.franchise.domain.eventtype.EventTypeConstants;
import com.railcab.franchise.domain.eventtype.UnknownEventTypeException;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;
import com.railcab.franchise.support.TestSettings;

/** The event type catalog (V26) on a real PostgreSQL: the seed, organization rows and overrides, organizations apart, and the plan check. */
class EventTypeCatalogOnPostgresTest {

    private static final String A = "default";
    private static final String B = "org-b";

    private PostgresTestDatabase db;
    private RecordingAudit audit;
    private EventTypeService catalog;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        audit = new RecordingAudit();
        catalog = new EventTypeService(new JdbcEventTypeStore(db.jdbc()), audit, PostgresTestDatabase.CLOCK);
    }

    private static List<String> codes(List<EventTypeUseCase.View> views) {
        return views.stream().map(v -> v.eventType().code()).toList();
    }

    @Test
    void theSharedCatalogIsSeededWithTheApplicationsOfUam() {
        List<EventTypeUseCase.View> all = catalog.list(A, null, false);

        assertThat(codes(all)).containsExactly("DRIVER_SUBSCRIPTION", "RIDE_COMPLETED", "PURCHASE_COMPLETED", "FOOD_ORDER_DELIVERED", "MARRIAGE_CONFIRMED",
                "MATRIMONY_ACTIVATION", "MATRIMONY_CREDIT_PACK", "MATRIMONY_OFFLINE_SALE", "MATRIMONY_ONBOARDING_FEE", "MATRIMONY_SUBSCRIPTION");
        assertThat(all).allSatisfy(v -> assertThat(v.shared()).isTrue());
        EventType ride = catalog.requireKnown(A, "ride_completed");
        assertThat(ride.applicationCode()).isEqualTo("BESTRIDE_RIDER_APP");
        assertThat(ride.locationBased()).isTrue();
        assertThat(codes(catalog.list(A, "pasupu_kumkuma_matrimony_app", true))).hasSize(6);
    }

    @Test
    void legacyCatalogBelongsOnlyToDefaultAndOtherOrganizationsCanOwnTheSameCode() {
        assertThat(catalog.list(B, null, false)).isEmpty();
        assertThatThrownBy(() -> catalog.requireKnown(B, "RIDE_COMPLETED")).isInstanceOf(UnknownEventTypeException.class);
        assertThatThrownBy(() -> catalog.update(B, "admin", "RIDE_COMPLETED",
                new Command(null, null, null, null, false, 1L))).isInstanceOf(FranchiseException.class);

        catalog.create(B, "admin", new Command("RIDE_COMPLETED", "BESTRIDE_RIDER_APP", "Org B rides", true, true, null));
        assertThat(catalog.requireActive(B, "RIDE_COMPLETED").description()).isEqualTo("Org B rides");
        assertThat(codes(catalog.list(B, null, false))).containsExactly("RIDE_COMPLETED");
        assertThat(catalog.requireActive(A, "RIDE_COMPLETED").description()).isEqualTo("A finished ride");
        assertThat(catalog.list("org-c", null, false)).isEmpty();
    }

    @Test
    void locationBasedFollowsTheActiveEventTypesOfTheApplication() {
        assertThat(catalog.isLocationBased("BESTRIDE_RIDER_APP")).isTrue();
        assertThat(catalog.isLocationBased("FOOD_DELIVER_APP")).isTrue();
        assertThat(catalog.isLocationBased("PASUPU_KUMKUMA_MATRIMONY_APP")).isFalse();
        assertThat(catalog.isLocationBased("ECOMMERCE_APP")).isFalse();
        assertThat(catalog.isLocationBased("UNKNOWN_APP")).isFalse();
        assertThat(catalog.isLocationBased(null)).isFalse();
        // whether the catalog speaks for an application at all (else the place rule falls back to the fixed list)
        assertThat(catalog.hasApplication("bestride_rider_app")).isTrue();
        assertThat(catalog.hasApplication("UNKNOWN_APP")).isFalse();
        assertThat(catalog.hasApplication(null)).isFalse();

        // An organization switching the food event off only changes its own view.
        catalog.update(A, "admin", "FOOD_ORDER_DELIVERED", new Command(null, null, null, null, false, 1L));
        assertThat(catalog.isLocationBased(A, "FOOD_DELIVER_APP")).isFalse();
        assertThat(catalog.isLocationBased(B, "FOOD_DELIVER_APP")).isFalse();
        assertThat(catalog.isLocationBased("FOOD_DELIVER_APP")).isTrue();
    }

    @Test
    void anOrganizationAddsItsOwnEventTypeThatNoOtherOrganizationSees() {
        EventTypeUseCase.View created = catalog.create(A, "admin", new Command("parcel_delivered", "food_deliver_app", " A parcel ", true, null, null));

        assertThat(created.shared()).isFalse();
        assertThat(created.eventType().code()).isEqualTo("PARCEL_DELIVERED");
        assertThat(created.eventType().applicationCode()).isEqualTo("FOOD_DELIVER_APP");
        assertThat(created.eventType().description()).isEqualTo("A parcel");
        assertThat(created.eventType().active()).isTrue();
        assertThat(codes(catalog.list(A, null, false))).contains("PARCEL_DELIVERED");
        assertThat(codes(catalog.list(B, null, false))).doesNotContain("PARCEL_DELIVERED");
        assertThatThrownBy(() -> catalog.requireKnown(B, "PARCEL_DELIVERED")).isInstanceOf(UnknownEventTypeException.class);
        assertThat(audit.actions()).containsExactly("EVENT_TYPE_CREATED");
    }

    @Test
    void aCodeThatExistsCannotBeAddedAgain() {
        catalog.create(A, "admin", new Command("PARCEL_DELIVERED", "FOOD_DELIVER_APP", null, null, null, null));

        assertThatThrownBy(() -> catalog.create(A, "admin", new Command("PARCEL_DELIVERED", "FOOD_DELIVER_APP", null, null, null, null)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
        assertThatThrownBy(() -> catalog.create(A, "admin", new Command("RIDE_COMPLETED", "BESTRIDE_RIDER_APP", null, null, null, null)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
        assertThatThrownBy(() -> catalog.create(A, "admin", new Command("bad code!", "FOOD_DELIVER_APP", null, null, null, null)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID));
    }

    @Test
    void changingASharedCodeGivesTheOrganizationItsOwnOverride() {
        EventTypeUseCase.View changed = catalog.update(A, "admin", "RIDE_COMPLETED",
                new Command(null, "BESTRIDE_RIDER_APP", "Rides in our cities", null, false, 1L));

        assertThat(changed.shared()).isFalse();
        assertThat(changed.eventType().active()).isFalse();
        assertThat(changed.eventType().locationBased()).isTrue();
        assertThat(catalog.requireKnown(A, "RIDE_COMPLETED").description()).isEqualTo("Rides in our cities");
        assertThatThrownBy(() -> catalog.requireActive(A, "RIDE_COMPLETED")).isInstanceOf(UnknownEventTypeException.class);
        // the shared row and every other organization are untouched
        assertThatThrownBy(() -> catalog.requireActive(B, "RIDE_COMPLETED")).isInstanceOf(UnknownEventTypeException.class);
        assertThat(catalog.requireActive(null, "RIDE_COMPLETED").description()).isEqualTo("A finished ride");
        assertThat(audit.last().before()).isInstanceOf(EventType.class);
    }

    @Test
    void anOwnRowIsChangedUnderItsVersion() {
        catalog.create(A, "admin", new Command("PARCEL_DELIVERED", "FOOD_DELIVER_APP", "first", null, null, null));

        EventTypeUseCase.View v2 = catalog.update(A, "admin", "PARCEL_DELIVERED", new Command("PARCEL_DELIVERED", null, "second", false, null, 1L));

        assertThat(v2.eventType().version()).isEqualTo(2L);
        assertThat(v2.eventType().description()).isEqualTo("second");
        assertThatThrownBy(() -> catalog.update(A, "admin", "PARCEL_DELIVERED", new Command(null, null, "stale", null, null, 1L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
    }

    @Test
    void aChangeNeedsAKnownCodeAVersionAndKeepsTheCodeAndApplication() {
        assertThatThrownBy(() -> catalog.update(A, "admin", "NOPE", new Command(null, null, null, null, null, 1L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> catalog.update(A, "admin", "RIDE_COMPLETED", new Command(null, null, null, null, null, null)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> catalog.update(A, "admin", "RIDE_COMPLETED", new Command("OTHER", null, null, null, null, 1L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> catalog.update(A, "admin", "RIDE_COMPLETED", new Command(null, "FOOD_DELIVER_APP", null, null, null, 1L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> catalog.update(A, "admin", "RIDE_COMPLETED", new Command(null, null, null, null, null, 7L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
    }

    @Test
    void anUnknownOrMalformedCodeIsRefusedWithItsOwnErrorCode() {
        assertThatThrownBy(() -> catalog.requireKnown(A, "TELEPORTED"))
                .isInstanceOfSatisfying(UnknownEventTypeException.class, e -> assertThat(e.eventType()).isEqualTo("TELEPORTED"));
        assertThatThrownBy(() -> catalog.requireKnown(A, "no spaces")).isInstanceOf(UnknownEventTypeException.class);
        assertThatThrownBy(() -> catalog.requireKnown(A, null)).isInstanceOf(UnknownEventTypeException.class);
        assertThat(EventTypeConstants.UNKNOWN_EVENT_TYPE_CODE).isEqualTo("UNKNOWN_EVENT_TYPE");
    }

    @Test
    void aNewEventTypePlanMustNameAnActiveEventTypeOfTheCatalog() {
        JdbcFranchiseStore franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        JdbcCommissionPlanStore planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        CommissionPlanService plans = new CommissionPlanService(planStore, franchises, TestSettings.core(), audit, PostgresTestDatabase.CLOCK, catalog);

        var saved = plans.create(A, "admin", planOf("RIDE_COMPLETED"));
        assertThat(saved.plan().scope().eventType()).isEqualTo("RIDE_COMPLETED");

        assertThatThrownBy(() -> plans.create(A, "admin", planOf("TELEPORTED"))).isInstanceOf(UnknownEventTypeException.class);
        catalog.update(A, "admin", "MARRIAGE_CONFIRMED", new Command(null, null, null, null, false, 1L));
        assertThatThrownBy(() -> plans.create(A, "admin", planOf("MARRIAGE_CONFIRMED"))).isInstanceOf(UnknownEventTypeException.class);
        // a plan of another level never looks at the catalog
        assertThat(plans.create(A, "admin", new CommissionPlanUseCase.Command(RuleScope.ofVertical("RIDE"), LocalDate.parse("2026-11-01"), null,
                GstTreatment.INCLUSIVE, null, RoundingMode.HALF_UP, CommissionParty.OWNER, null, null, null, null, lines(), null))).isNotNull();
    }

    private static CommissionPlanUseCase.Command planOf(String eventType) {
        return new CommissionPlanUseCase.Command(RuleScope.ofEventType(eventType, "BESTRIDE_RIDER_APP"), LocalDate.parse("2026-11-01"), null,
                GstTreatment.INCLUSIVE, null, RoundingMode.HALF_UP, CommissionParty.OWNER, null, null, null, null, lines(), null);
    }

    private static List<PlanLine> lines() {
        return List.of(new PlanLine(CommissionParty.PLATFORM, 4000), new PlanLine(CommissionParty.OWNER, 6000));
    }
}
