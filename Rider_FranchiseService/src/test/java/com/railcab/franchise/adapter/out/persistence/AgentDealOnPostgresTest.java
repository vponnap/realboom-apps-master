package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.application.AgentDealService;
import com.railcab.franchise.application.AgentDealUseCase;
import com.railcab.franchise.application.AgentDealUseCase.DealSheet;
import com.railcab.franchise.application.AgentDealUseCase.SetCommand;
import com.railcab.franchise.application.LedgerQueryUseCase;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.deal.AgentDeal;
import com.railcab.franchise.domain.deal.AgentDealRules;
import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.AgentDealStore;
import com.railcab.franchise.domain.deal.PayoutCycle;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/** The agent deal against a real PostgreSQL: bounds, notice period, effective dating, tenant isolation and atomicity. */
class AgentDealOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String OWNER = "owner-1";
    private static final String AGENT = "agent-1";
    private static final String APP = "MATRIMONY";
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 31);
    private static final AgentDealSettings SETTINGS = new AgentDealSettings(1000, 2000, 7, new BigDecimal("0"), new BigDecimal("0"), PayoutCycle.MONTHLY);

    private PostgresTestDatabase db;
    private AgentDealStore store;
    private FranchiseStore franchises;
    private LedgerQueryUseCase ledger;
    private RecordingAudit audit;
    private AgentDealUseCase service;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcAgentDealStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        franchises = mock(FranchiseStore.class);
        ledger = mock(LedgerQueryUseCase.class);
        when(ledger.entries(any(), any(), any())).thenReturn(new Paging.Result<>(List.of(), 0, 20, 0));
        audit = new RecordingAudit();
        service = new AgentDealService(store, franchises, ledger, SETTINGS, audit, db.transaction(), PostgresTestDatabase.CLOCK);
        franchise(A, "f-a");
        franchise(B, "f-b");
    }

    private void franchise(String tenant, String id) {
        db.jdbc().update("insert into franchise (id, tenant_id, code, owner_user_id, status, version, created_at, updated_at) values (:id, :t, :id, :o, 'ACTIVE', 0, now(), now())",
                new MapSqlParameterSource("id", id).addValue("t", tenant).addValue("o", OWNER));
        when(franchises.find(tenant, id)).thenReturn(Optional.of(new FranchiseView(id, id, id, OWNER, "ACTIVE", 5, 1,
                List.of(new ApplicationView(APP, 5, 1, new BigDecimal("0"), "INR")))));
        when(franchises.hasAgent(tenant, id, APP, AGENT)).thenReturn(true);
    }

    private static SetCommand cmd(String franchiseId, int rate, LocalDate from) {
        return new SetCommand(franchiseId, APP, AGENT, rate, from, null, null, null);
    }

    private static void invalid(Runnable action, String text) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(FranchiseException.class, e -> {
            assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID);
            assertThat(e.getMessage()).contains(text);
        });
    }

    private long rows() {
        return db.jdbc().queryForObject("select count(*) from agent_deal", new MapSqlParameterSource(), Long.class);
    }

    @Test
    void aFirstDealStartsTodayWithPayoutDefaultsFromSettingsAndIsAudited() {
        DealSheet sheet = service.set(A, OWNER, cmd("f-a", 1500, null));

        assertThat(sheet.current().rateBp()).isEqualTo(1500);
        assertThat(sheet.current().effectiveFrom()).isEqualTo(TODAY);
        assertThat(sheet.current().dealVersion()).isEqualTo(1);
        assertThat(sheet.current().payoutCycle()).isEqualTo(PayoutCycle.MONTHLY);
        assertThat(sheet.current().minimumPayoutAmount()).isEqualByComparingTo("0");
        assertThat(sheet.current().payoutFeeAmount()).isEqualByComparingTo("0");
        assertThat(sheet.current().currency()).isEqualTo("INR");
        assertThat(sheet.upcoming()).isEmpty();
        assertThat(audit.actions()).containsExactly("AGENT_DEAL_CREATED");
        assertThat(audit.last().after()).isEqualTo(sheet.current());
    }

    @Test
    void theRateMustStayWithinThePlatformBounds() {
        invalid(() -> service.set(A, OWNER, cmd("f-a", 999, null)), "between 10% and 20%");
        invalid(() -> service.set(A, OWNER, cmd("f-a", 2001, null)), "between 10% and 20%");
        assertThat(service.set(A, OWNER, cmd("f-a", 1000, null)).current().rateBp()).isEqualTo(1000);
        assertThat(service.set(A, OWNER, cmd("f-a", 2000, TODAY.plusDays(7))).upcoming()).hasSize(1);
        assertThat(rows()).isEqualTo(2);
    }

    @Test
    void aChangeNeedsTheNoticePeriodAndNeverTouchesTheVersionInEffect() {
        service.set(A, OWNER, cmd("f-a", 1800, null));

        invalid(() -> service.set(A, OWNER, cmd("f-a", 1200, TODAY.plusDays(6))), "7 days' notice");
        invalid(() -> service.set(A, OWNER, cmd("f-a", 1200, TODAY)), "7 days' notice");

        DealSheet sheet = service.set(A, OWNER, cmd("f-a", 1200, null));
        assertThat(sheet.current().rateBp()).isEqualTo(1800);
        assertThat(sheet.upcoming()).singleElement().satisfies(d -> {
            assertThat(d.rateBp()).isEqualTo(1200);
            assertThat(d.effectiveFrom()).isEqualTo(TODAY.plusDays(7));
            assertThat(d.dealVersion()).isEqualTo(2);
        });
        assertThat(audit.actions()).containsExactly("AGENT_DEAL_CREATED", "AGENT_DEAL_CHANGED");
    }

    @Test
    void earningsAlreadyAccruedKeepTheOldRateBecauseTheRateIsLookedUpByTheEventDay() {
        service.set(A, OWNER, cmd("f-a", 1800, null));
        List<AgentDeal> history = service.set(A, OWNER, cmd("f-a", 1200, TODAY.plusDays(10))).history();

        assertThat(AgentDealRules.inEffectOn(history, TODAY.plusDays(9)).orElseThrow().rateBp()).isEqualTo(1800);
        assertThat(AgentDealRules.inEffectOn(history, TODAY.plusDays(10)).orElseThrow().rateBp()).isEqualTo(1200);
        assertThat(AgentDealRules.inEffectOn(history, TODAY.minusDays(1))).isEmpty();
    }

    @Test
    void anAnnouncedChangeThatHasNotStartedIsReplacedByTheNextOneAndTheReplacedOneIsAudited() {
        service.set(A, OWNER, cmd("f-a", 1800, null));
        service.set(A, OWNER, cmd("f-a", 1200, TODAY.plusDays(7)));

        DealSheet sheet = service.set(A, OWNER, cmd("f-a", 1400, TODAY.plusDays(14)));

        assertThat(sheet.history()).extracting(AgentDeal::rateBp).containsExactly(1800, 1400);
        assertThat(sheet.upcoming()).singleElement().satisfies(d -> assertThat(d.effectiveFrom()).isEqualTo(TODAY.plusDays(14)));
        assertThat(audit.last().action()).isEqualTo("AGENT_DEAL_CHANGED");
        assertThat(audit.last().before().toString()).contains("replacedUpcoming").contains("1200");
    }

    @Test
    void aRejectedChangeLeavesTheAnnouncedOneInPlace() {
        service.set(A, OWNER, cmd("f-a", 1800, null));
        service.set(A, OWNER, cmd("f-a", 1200, TODAY.plusDays(7)));

        invalid(() -> service.set(A, OWNER, cmd("f-a", 1400, TODAY.plusDays(2))), "notice");
        invalid(() -> service.set(A, OWNER, cmd("f-a", 5000, null)), "between");

        assertThat(service.read(A, OWNER, "f-a", APP, AGENT).upcoming()).singleElement().satisfies(d -> assertThat(d.rateBp()).isEqualTo(1200));
    }

    @Test
    void aFailingInsertRollsBackTheRemovalOfTheAnnouncedChange() {
        service.set(A, OWNER, cmd("f-a", 1800, null));
        service.set(A, OWNER, cmd("f-a", 1200, TODAY.plusDays(7)));
        AgentDealStore failing = new AgentDealStore() {
            @Override public void lock(String t, String f) { store.lock(t, f); }
            @Override public List<AgentDeal> history(String t, String f, String a, String u) { return store.history(t, f, a, u); }
            @Override public List<AgentDeal> forAgent(String t, String u) { return store.forAgent(t, u); }
            @Override public List<AgentDeal> deletePending(String t, String f, String a, String u, LocalDate d) { return store.deletePending(t, f, a, u, d); }
            @Override public AgentDeal insert(AgentDeal deal) { throw new IllegalStateException("boom"); }
        };
        AgentDealUseCase broken = new AgentDealService(failing, franchises, ledger, SETTINGS, audit, db.transaction(), PostgresTestDatabase.CLOCK);

        assertThatThrownBy(() -> broken.set(A, OWNER, cmd("f-a", 1400, TODAY.plusDays(20)))).isInstanceOf(IllegalStateException.class);

        assertThat(service.read(A, OWNER, "f-a", APP, AGENT).upcoming()).singleElement().satisfies(d -> assertThat(d.rateBp()).isEqualTo(1200));
        assertThat(audit.actions()).containsExactly("AGENT_DEAL_CREATED", "AGENT_DEAL_CHANGED");
    }

    @Test
    void payoutTermsAreStoredAndValidated() {
        DealSheet sheet = service.set(A, OWNER, new SetCommand("f-a", APP, AGENT, 1500, null, new BigDecimal("500"), new BigDecimal("12.50"), PayoutCycle.WEEKLY));

        assertThat(sheet.current().minimumPayoutAmount()).isEqualByComparingTo("500.00");
        assertThat(sheet.current().payoutFeeAmount()).isEqualByComparingTo("12.50");
        assertThat(sheet.current().payoutCycle()).isEqualTo(PayoutCycle.WEEKLY);
        invalid(() -> service.set(A, OWNER, new SetCommand("f-a", APP, AGENT, 1500, TODAY.plusDays(7), new BigDecimal("-1"), null, null)), "minimumPayoutAmount");
        invalid(() -> service.set(A, OWNER, new SetCommand("f-a", APP, AGENT, 1500, TODAY.plusDays(7), null, new BigDecimal("1.234"), null)), "payoutFeeAmount");
    }

    @Test
    void onlyTheOwnerOfTheFranchiseMaySetOrReadAndOnlyForItsAgentsAndApplications() {
        for (Runnable action : List.<Runnable>of(() -> service.set(A, "someone-else", cmd("f-a", 1500, null)),
                () -> service.read(A, "someone-else", "f-a", APP, AGENT), () -> service.set(A, OWNER, cmd("nope", 1500, null)),
                () -> service.set(A, OWNER, new SetCommand("f-a", "RIDE", AGENT, 1500, null, null, null, null)),
                () -> service.set(A, OWNER, new SetCommand("f-a", APP, "stranger", 1500, null, null, null, null)))) {
            assertThatThrownBy(action::run).isInstanceOfSatisfying(FranchiseException.class,
                    e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        }
        assertThat(rows()).isZero();
    }

    @Test
    void anotherOrganizationNeverSeesOrChangesTheDeal() {
        service.set(A, OWNER, cmd("f-a", 1500, null));

        assertThat(store.history(B, "f-a", APP, AGENT)).isEmpty();
        assertThat(store.forAgent(B, AGENT)).isEmpty();
        assertThat(store.deletePending(B, "f-a", APP, AGENT, TODAY.minusYears(1))).isEmpty();
        assertThatThrownBy(() -> service.read(B, OWNER, "f-a", APP, AGENT)).isInstanceOf(FranchiseException.class);
        service.set(B, OWNER, cmd("f-b", 1900, null));
        assertThat(service.mine(A, AGENT).deals()).singleElement().satisfies(s -> assertThat(s.current().rateBp()).isEqualTo(1500));
        assertThat(service.mine(B, AGENT).deals()).singleElement().satisfies(s -> assertThat(s.current().rateBp()).isEqualTo(1900));
        assertThat(rows()).isEqualTo(2);
    }

    @Test
    void anAgentReadsOnlyTheirOwnDealWithTheRulesAndTheirLatestEarnings() {
        service.set(A, OWNER, cmd("f-a", 1500, null));
        LedgerEntry entry = new LedgerEntry("e1", A, "f-a", "ev1", "SALE", CommissionParty.AGENT, AGENT, new BigDecimal("150.00"), "INR", "plan-1", 3,
                PostgresTestDatabase.NOW, null);
        when(ledger.entries(eq(A), any(LedgerQueryUseCase.Query.class), any(Paging.Query.class)))
                .thenReturn(new Paging.Result<>(List.of(entry), 0, 20, 1));

        AgentDealUseCase.MyDeals mine = service.mine(A, AGENT);

        assertThat(mine.deals()).singleElement().satisfies(s -> assertThat(s.current().rateBp()).isEqualTo(1500));
        assertThat(mine.rules()).isEqualTo(SETTINGS);
        assertThat(mine.recentEarnings()).containsExactly(entry);
        assertThat(service.mine(A, "other-agent").deals()).isEmpty();
    }
}
