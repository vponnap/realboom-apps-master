package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchisePlanService;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/** The plan rules on a real PostgreSQL: what is normalized, what is refused, and that each organization has its own plans. */
class FranchisePlanServiceOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";

    private FranchisePlanService service;
    private FakeUamAccess uam;
    private RecordingAudit audit;

    @BeforeEach
    void setUp() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        uam = new FakeUamAccess();
        audit = new RecordingAudit();
        service = new FranchisePlanService(new JdbcFranchisePlanStore(db.jdbc(), PostgresTestDatabase.CLOCK),
                new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK), uam,
                new FranchiseSettings("RBM", 5, "O", "A", "INR", List.of("IN"), "https://ops.example.com"), audit);
    }

    private static PlanCommand command(String app, String country, String state, String city) {
        return new PlanCommand(app, country, "India", state, "Andhra", city, "", 20, new BigDecimal("100000"), null);
    }

    @Test
    void aPlanDetailIsReadOnlyFromItsOwnOrganization() {
        FranchisePlan saved = service.create(A, "u1", command("MATRIMONY", "IN", "", ""));
        assertThat(service.get(A, saved.id()).id()).isEqualTo(saved.id());
        assertThatThrownBy(() -> service.get(B, saved.id())).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
    }

    @Test
    void aPlanIsNormalizedCodesUpperCasedFeeToTwoDecimalsAndTheDefaultCurrency() {
        FranchisePlan plan = service.create(A, "u1", new PlanCommand(" matrimony ", "in", "India", "ap", "Andhra Pradesh", " Vizag ", " vsp ", 20,
                new BigDecimal("1000.5"), " "));

        assertThat(plan.applicationCode()).isEqualTo("MATRIMONY");
        assertThat(plan.countryCode()).isEqualTo("IN");
        assertThat(plan.stateCode()).isEqualTo("AP");
        assertThat(plan.city()).isEqualTo("Vizag");
        assertThat(plan.districtCode()).isEqualTo("VSP");
        assertThat(plan.fee()).isEqualByComparingTo("1000.50");
        assertThat(plan.currency()).isEqualTo("INR");
    }

    @Test
    void thePlansAreListedWithTheDefaultCurrencyAndTheAllowedCountries() {
        service.create(A, "u1", command("MATRIMONY", "IN", "", ""));

        FranchisePlans plans = service.plans(A);

        assertThat(plans.defaultCurrency()).isEqualTo("INR");
        assertThat(plans.countries()).containsExactly("IN");
        assertThat(plans.plans()).hasSize(1);
        assertThat(service.plans(B).plans()).isEmpty();
    }

    @Test
    void aCurrencyIsUpperCasedAndAnUnknownOneIsRefused() {
        assertThat(service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "", "", "", "", 1, BigDecimal.ONE, "usd")).currency()).isEqualTo("USD");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("FOOD", "IN", "", "", "", "", "", 1, BigDecimal.ONE, "QQQ1")))
                .hasMessageContaining("Unknown currency");
    }

    @Test
    void theSameAreaTwiceIsAConflictButAnotherOrganizationMayHaveIt() {
        service.create(A, "u1", command("MATRIMONY", "IN", "AP", "Vizag"));

        assertThatThrownBy(() -> service.create(A, "u1", command("matrimony", "in", "ap", "VIZAG"))).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        assertThat(service.create(B, "u1", command("MATRIMONY", "IN", "AP", "Vizag")).id()).isNotBlank();
    }

    @Test
    void theCommandIsCheckedForEveryRule() {
        assertThatThrownBy(() -> service.create(A, "u1", command(" ", "IN", "", ""))).hasMessageContaining("Application is required");
        assertThatThrownBy(() -> service.create(A, "u1", command("NOPE", "IN", "", ""))).hasMessageContaining("Unknown application");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "", "", "", "", 0, BigDecimal.ONE, null)))
                .hasMessageContaining("agent limit");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "", "", "", "", null, BigDecimal.ONE, null)))
                .hasMessageContaining("agent limit");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "", "", "", "", 1, new BigDecimal("-1"), null)))
                .hasMessageContaining("zero or more");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "", "", "", "", 1, null, null))).hasMessageContaining("zero or more");
        assertThatThrownBy(() -> service.create(A, "u1", command("RIDE", "IND", "", ""))).hasMessageContaining("two-letter");
        assertThatThrownBy(() -> service.create(A, "u1", command("RIDE", "US", "", ""))).hasMessageContaining("these countries only: IN");
        assertThatThrownBy(() -> service.create(A, "u1", command("RIDE", "", "AP", ""))).hasMessageContaining("needs a country");
        assertThatThrownBy(() -> service.create(A, "u1", command("RIDE", "", "", "Vizag"))).hasMessageContaining("needs a country");
        assertThatThrownBy(() -> service.create(A, "u1", command("RIDE", "IN", "ABCDEFGHIJK", ""))).hasMessageContaining("too long");
        assertThatThrownBy(() -> service.create(A, "u1", command("RIDE", "IN", "AP", "x".repeat(101)))).hasMessageContaining("too long");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "AP", "", "Vizag", "x".repeat(21), 1, BigDecimal.ONE, null)))
                .hasMessageContaining("too long");
        assertThatThrownBy(() -> service.create(A, "u1", new PlanCommand("RIDE", "IN", "", "AP", "", "", "VSP", 1, BigDecimal.ONE, null)))
                .hasMessageContaining("district's name");
    }

    @Test
    void aCountryListThatIsEmptyAllowsAnyCountry() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        FranchisePlanService anywhere = new FranchisePlanService(new JdbcFranchisePlanStore(db.jdbc(), PostgresTestDatabase.CLOCK),
                new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK), uam,
                new FranchiseSettings("RBM", 5, "O", "A", "INR"), audit);

        assertThat(anywhere.create(A, "u1", command("RIDE", "US", "", "")).countryCode()).isEqualTo("US");
    }

    @Test
    void aDisplayNameLongerThanTheColumnIsCutNotRefused() {
        FranchisePlan plan = service.create(A, "u1", new PlanCommand("RIDE", "IN", "c".repeat(150), "", null, "", "", 1, BigDecimal.ONE, null));

        assertThat(plan.countryName()).hasSize(100);
        assertThat(plan.stateName()).isEmpty();
    }

    @Test
    void aPlanIsChangedKeepingItsIdAndMovingOntoAnotherPlansAreaIsRefused() {
        FranchisePlan first = service.create(A, "u1", command("MATRIMONY", "IN", "AP", ""));
        service.create(A, "u1", command("MATRIMONY", "IN", "TS", ""));

        FranchisePlan changed = service.update(A, "u1", first.id(), new PlanCommand("MATRIMONY", "IN", "India", "AP", "Andhra", "Vizag", "", 40,
                new BigDecimal("5"), "INR"));

        assertThat(changed.id()).isEqualTo(first.id());
        assertThat(service.plans(A).plans()).filteredOn(p -> p.id().equals(first.id())).singleElement().satisfies(p -> {
            assertThat(p.agentLimit()).isEqualTo(40);
            assertThat(p.city()).isEqualTo("Vizag");
        });
        assertThatThrownBy(() -> service.update(A, "u1", first.id(), command("MATRIMONY", "IN", "TS", ""))).hasMessageContaining("already exists");
        assertThatThrownBy(() -> service.update(A, "u1", "missing", command("RIDE", "IN", "", ""))).hasMessageContaining("Franchise plan not found");
        assertThatThrownBy(() -> service.update(B, "u1", first.id(), command("RIDE", "IN", "", ""))).hasMessageContaining("Franchise plan not found");
    }

    @Test
    void aPlanIsDeletedOnlyByItsOwnOrganizationAndOnlyOnce() {
        FranchisePlan plan = service.create(A, "u1", command("MATRIMONY", "IN", "", ""));

        assertThatThrownBy(() -> service.delete(B, "u1", plan.id())).hasMessageContaining("Franchise plan not found");
        service.delete(A, "u1", plan.id());
        assertThatThrownBy(() -> service.delete(A, "u1", plan.id())).isInstanceOf(FranchiseException.class);
        assertThat(service.plans(A).plans()).isEmpty();
    }
}
