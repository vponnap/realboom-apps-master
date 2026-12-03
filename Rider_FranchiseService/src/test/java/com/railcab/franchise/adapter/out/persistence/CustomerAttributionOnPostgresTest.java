package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionLedgerService;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CustomerAttributionService;
import com.railcab.franchise.application.CustomerAttributionUseCase.Command;
import com.railcab.franchise.application.CustomerAttributionUseCase.Recorded;
import com.railcab.franchise.application.EventTypeService;
import com.railcab.franchise.application.PostingPartiesService;
import com.railcab.franchise.application.PostingPartiesUseCase.Sale;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.attribution.AttributionSource;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.eventtype.UnknownEventTypeException;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;
import com.railcab.franchise.support.TestSettings;

/**
 * Customer attribution (V27) on a real PostgreSQL: the idempotent upsert that never moves a customer, organizations apart, and the
 * posting path taking the AGENT and REFERRER from it when the caller names none.
 */
class CustomerAttributionOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE_APP = "BESTRIDE_RIDER_APP";
    private static final LocalDate DAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private JdbcCustomerAttributionStore store;
    private CustomerAttributionService attributions;
    private PostingPartiesService parties;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        JdbcFranchiseStore franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        franchises.insert(A, "f1", "RBM-00001", "owner-1");
        franchises.insert(A, "f9", "RBM-00009", "owner-9");
        franchises.insert(B, "f2", "RBM-00001", "owner-2");
        store = new JdbcCustomerAttributionStore(db.jdbc());
        attributions = new CustomerAttributionService(store, franchises, PostgresTestDatabase.CLOCK);
        parties = new PostingPartiesService(new EventTypeService(new JdbcEventTypeStore(db.jdbc()), new RecordingAudit(),
                PostgresTestDatabase.CLOCK), store);
    }

    private static Command agentAdded(String customer, String franchise, String agent) {
        return new Command(RIDE_APP, customer, franchise, agent, null, AttributionSource.AGENT_CREATED, null);
    }

    @Test
    void aFirstAttributionIsStoredAndARepeatChangesNothing() {
        Recorded first = attributions.record(A, agentAdded("cust-1", "f1", "agent-1"));
        Recorded again = attributions.record(A, agentAdded("cust-1", "f1", "agent-1"));

        assertThat(first.changed()).isTrue();
        assertThat(first.attribution().agentUserId()).isEqualTo("agent-1");
        assertThat(first.attribution().attributedAt()).isEqualTo(PostgresTestDatabase.NOW);
        assertThat(again.changed()).isFalse();
        assertThat(again.attribution()).isEqualTo(first.attribution());
        assertThat(db.jdbc().queryForObject("select count(*) from customer_attribution", Map.of(), Integer.class)).isEqualTo(1);
    }

    @Test
    void aLaterAttributionOnlyFillsWhatIsEmptyAndNeverMovesTheCustomer() {
        attributions.record(A, agentAdded("cust-1", "f1", "agent-1"));

        Recorded referral = attributions.record(A, new Command("bestride_rider_app", "cust-1", "f9", "agent-2", "ref-7",
                AttributionSource.REFERRAL_CODE, Instant.parse("2025-01-01T00:00:00Z")));

        assertThat(referral.changed()).isTrue();
        assertThat(referral.attribution().franchiseId()).isEqualTo("f1");
        assertThat(referral.attribution().agentUserId()).isEqualTo("agent-1");
        assertThat(referral.attribution().referrerUserId()).isEqualTo("ref-7");
        assertThat(referral.attribution().source()).isEqualTo(AttributionSource.AGENT_CREATED);
        assertThat(referral.attribution().attributedAt()).isEqualTo(PostgresTestDatabase.NOW);
    }

    @Test
    void theStoreItselfNeverOverwritesASetField() {
        var stored = store.upsert(new com.railcab.franchise.domain.attribution.CustomerAttribution(A, RIDE_APP, "cust-1", "f1", "agent-1",
                null, AttributionSource.AGENT_CREATED, PostgresTestDatabase.NOW, PostgresTestDatabase.NOW));
        var racing = store.upsert(new com.railcab.franchise.domain.attribution.CustomerAttribution(A, RIDE_APP, "cust-1", "f9", "agent-2",
                "ref-1", AttributionSource.BACKFILL, PostgresTestDatabase.NOW, PostgresTestDatabase.NOW));

        assertThat(stored.agentUserId()).isEqualTo("agent-1");
        assertThat(racing.agentUserId()).isEqualTo("agent-1");
        assertThat(racing.franchiseId()).isEqualTo("f1");
        assertThat(racing.referrerUserId()).isEqualTo("ref-1");
        assertThat(racing.source()).isEqualTo(AttributionSource.AGENT_CREATED);
    }

    @Test
    void anOrganizationNeverSeesAnotherOrganizationsAttribution() {
        attributions.record(A, agentAdded("cust-1", "f1", "agent-1"));

        assertThat(attributions.find(A, RIDE_APP, "cust-1")).isPresent();
        assertThat(attributions.find(B, RIDE_APP, "cust-1")).isEmpty();
        // org B cannot name org A's franchise either
        assertThatThrownBy(() -> attributions.record(B, agentAdded("cust-1", "f1", "agent-1")))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID));
        Map<CommissionParty, String> refs = new EnumMap<>(CommissionParty.class);
        parties.complete(new Sale(B, RIDE_APP, "RIDE_COMPLETED", "f2", "cust-1"), refs);
        assertThat(refs).isEmpty();
    }

    @Test
    void anAttributionNamesSomebodyAndEverythingItNeeds() {
        assertThatThrownBy(() -> attributions.record(A, new Command(RIDE_APP, "cust-1", " ", null, null, AttributionSource.BACKFILL, null)))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> attributions.record(A, new Command(RIDE_APP, "cust-1", null, "agent-1", null, null, null)))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> attributions.record(A, new Command(null, "cust-1", null, "agent-1", null, AttributionSource.BACKFILL, null)))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> attributions.record(" ", agentAdded("cust-1", null, "agent-1"))).isInstanceOf(FranchiseException.class);
        assertThat(attributions.record(A, agentAdded("cust-2", null, "agent-1")).attribution().franchiseId()).isNull();
    }

    @Test
    void theAttributedAgentAndReferrerAreUsedWhenTheCallerNamesNone() {
        attributions.record(A, new Command(RIDE_APP, "cust-1", "f1", "agent-1", "ref-1", AttributionSource.AGENT_CREATED, null));
        Map<CommissionParty, String> refs = new EnumMap<>(CommissionParty.class);

        parties.complete(new Sale(A, "bestride_rider_app", "RIDE_COMPLETED", "f1", "cust-1"), refs);

        assertThat(refs).containsEntry(CommissionParty.AGENT, "agent-1").containsEntry(CommissionParty.REFERRER, "ref-1");
    }

    @Test
    void anAgentOrReferrerTheCallerNamedWins() {
        attributions.record(A, new Command(RIDE_APP, "cust-1", "f1", "agent-1", "ref-1", AttributionSource.AGENT_CREATED, null));
        Map<CommissionParty, String> refs = new EnumMap<>(CommissionParty.class);
        refs.put(CommissionParty.AGENT, "agent-explicit");
        refs.put(CommissionParty.REFERRER, "ref-explicit");

        parties.complete(new Sale(A, RIDE_APP, "RIDE_COMPLETED", "f1", "cust-1"), refs);

        assertThat(refs).containsEntry(CommissionParty.AGENT, "agent-explicit").containsEntry(CommissionParty.REFERRER, "ref-explicit");
    }

    @Test
    void anAgentOfAnotherFranchiseOrOfACompanyRunSaleIsNotUsedButTheReferrerIs() {
        attributions.record(A, new Command(RIDE_APP, "cust-1", "f1", "agent-1", "ref-1", AttributionSource.AGENT_CREATED, null));

        Map<CommissionParty, String> otherFranchise = new EnumMap<>(CommissionParty.class);
        parties.complete(new Sale(A, RIDE_APP, "RIDE_COMPLETED", "f9", "cust-1"), otherFranchise);
        Map<CommissionParty, String> companyRun = new EnumMap<>(CommissionParty.class);
        parties.complete(new Sale(A, RIDE_APP, "RIDE_COMPLETED", null, "cust-1"), companyRun);
        Map<CommissionParty, String> noCustomer = new EnumMap<>(CommissionParty.class);
        parties.complete(new Sale(A, RIDE_APP, "RIDE_COMPLETED", "f1", null), noCustomer);

        assertThat(otherFranchise).containsOnlyKeys(CommissionParty.REFERRER);
        assertThat(companyRun).containsOnlyKeys(CommissionParty.REFERRER);
        assertThat(noCustomer).isEmpty();
    }

    @Test
    void aPostingWithAnEventTypeTheCatalogDoesNotKnowIsRefused() {
        assertThatThrownBy(() -> parties.complete(new Sale(A, RIDE_APP, "RIDE_TELEPORTED", "f1", "cust-1"), new EnumMap<>(CommissionParty.class)))
                .isInstanceOf(UnknownEventTypeException.class);
    }

    @Test
    void theAgentShareOfASaleIsBookedToTheAttributedAgent() {
        JdbcCommissionPlanStore plans = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        plans.save(new CommissionPlan("plan-a", A, RIDE_APP, 1, LocalDate.parse("2026-01-01"), null, new BigDecimal("0.18"), true,
                RoundingMode.HALF_UP, CommissionParty.OWNER, List.of(new PlanLine(CommissionParty.PLATFORM, 4000),
                new PlanLine(CommissionParty.AGENT, 1000), new PlanLine(CommissionParty.OWNER, 5000))));
        RuleResolver rules = new RuleResolver(new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK), plans,
                new JdbcReferralPlanStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK),
                new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK));
        JdbcLedgerStore ledger = new JdbcLedgerStore(db.jdbc());
        CommissionLedgerService service = new CommissionLedgerService(rules, ledger, new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK),
                db.transaction(), PostgresTestDatabase.CLOCK, TestSettings.core());
        attributions.record(A, agentAdded("cust-1", "f1", "agent-1"));
        Map<CommissionParty, String> refs = new EnumMap<>(CommissionParty.class);
        refs.put(CommissionParty.OWNER, "owner-1");

        parties.complete(new Sale(A, RIDE_APP, "RIDE_COMPLETED", "f1", "cust-1"), refs);
        service.post(new PostCommand(A, "f1", "ride-completed:r1", "RIDE_COMPLETED", RIDE_APP, new BigDecimal("118"), "INR", DAY, refs, 0));

        LedgerEntry agentShare = ledger.entriesOfEvent(A, "ride-completed:r1").stream()
                .filter(e -> e.party() == CommissionParty.AGENT).findFirst().orElseThrow();
        assertThat(agentShare.partyRef()).isEqualTo("agent-1");
        assertThat(agentShare.amount()).isEqualByComparingTo("10.00");
    }
}
