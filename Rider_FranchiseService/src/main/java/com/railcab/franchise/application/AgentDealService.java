package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.deal.AgentDeal;
import com.railcab.franchise.domain.deal.AgentDealRules;
import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.AgentDealStore;

/**
 * Keeps the agent deals. A version is append-only: a change is a new version that starts on a future day (the notice period after it
 * is announced), so earnings accrued under the old version are never repriced. The rate must stay within the platform bounds. Reading
 * and changing the deal of an agent needs the franchise's owner; the agent reads their own. The check of the history, the removal of
 * a not-yet-started version and the insert of the new one happen in one transaction under a lock on the franchise.
 */
@Service
public class AgentDealService implements AgentDealUseCase {

    private static final String SUBJECT = "AGENT_DEAL";
    private static final int RECENT_EARNINGS = 20;
    private static final int SCALE = 2;

    private final AgentDealStore deals;
    private final FranchiseStore franchises;
    private final LedgerQueryUseCase ledger;
    private final AgentDealSettings settings;
    private final AuditRecorder audit;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public AgentDealService(AgentDealStore deals, FranchiseStore franchises, LedgerQueryUseCase ledger, AgentDealSettings settings,
                            AuditRecorder audit, TransactionTemplate transaction, Clock clock) {
        this.deals = deals;
        this.franchises = franchises;
        this.ledger = ledger;
        this.settings = settings;
        this.audit = audit;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public DealSheet set(String tenantId, String callerUserId, SetCommand c) {
        if (c.rateBp() == null || c.rateBp() < settings.minRateBp() || c.rateBp() > settings.maxRateBp()) {
            throw FranchiseException.invalid("The agent's rate must be between " + percent(settings.minRateBp()) + " and "
                    + percent(settings.maxRateBp()) + " (platform limits)");
        }
        BigDecimal minimum = money(c.minimumPayoutAmount(), settings.defaultMinimumPayout(), "minimumPayoutAmount");
        BigDecimal fee = money(c.payoutFeeAmount(), settings.defaultPayoutFee(), "payoutFeeAmount");
        FranchiseView franchise = requireOwned(tenantId, callerUserId, c.franchiseId());
        ApplicationView application = franchise.applications().stream().filter(a -> a.applicationCode().equalsIgnoreCase(c.applicationCode()))
                .findFirst().orElseThrow(() -> FranchiseException.notFound("Application not found in the franchise: " + c.applicationCode()));
        String app = application.applicationCode();
        if (c.currency() != null && application.currency() != null && !c.currency().equalsIgnoreCase(application.currency())) {
            throw FranchiseException.invalid("The payout amounts must be in " + application.currency() + ", the currency of " + app);
        }
        if (!franchises.hasAgent(tenantId, c.franchiseId(), app, c.agentUserId())) {
            throw FranchiseException.notFound("Agent not found in the franchise: " + c.agentUserId());
        }
        LocalDate today = LocalDate.now(clock);
        AuditRecorder.Change change = transaction.execute(status -> {
            deals.lock(tenantId, c.franchiseId());
            List<AgentDeal> history = deals.history(tenantId, c.franchiseId(), app, c.agentUserId());
            AgentDeal current = AgentDealRules.inEffectOn(history, today).orElse(null);
            LocalDate earliest = current == null ? today : today.plusDays(settings.noticeDays());
            LocalDate start = c.effectiveFrom() == null ? earliest : c.effectiveFrom();
            if (start.isBefore(earliest)) {
                throw FranchiseException.invalid(current == null ? "The deal cannot start in the past"
                        : "A change needs " + settings.noticeDays() + " days' notice: it can start on " + earliest + " at the earliest");
            }
            List<AgentDeal> replaced = deals.deletePending(tenantId, c.franchiseId(), app, c.agentUserId(), today);
            AgentDeal saved = deals.insert(new AgentDeal(UUID.randomUUID().toString(), tenantId, c.franchiseId(), app, c.agentUserId(), 0,
                    c.rateBp(), minimum, fee, c.payoutCycle() == null ? settings.defaultPayoutCycle() : c.payoutCycle(), application.currency(),
                    start, settings.noticeDays(), callerUserId, clock.instant()));
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("inEffect", current);
            before.put("replacedUpcoming", replaced);
            return new AuditRecorder.Change(tenantId, callerUserId, current == null && replaced.isEmpty() ? "AGENT_DEAL_CREATED" : "AGENT_DEAL_CHANGED",
                    SUBJECT, saved.id(), before, saved);
        });
        audit.record(change);
        return sheet(c.franchiseId(), app, c.agentUserId(), deals.history(tenantId, c.franchiseId(), app, c.agentUserId()), today);
    }

    @Override
    public DealSheet read(String tenantId, String callerUserId, String franchiseId, String applicationCode, String agentUserId) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId);
        String app = franchise.applications().stream().map(ApplicationView::applicationCode).filter(a -> a.equalsIgnoreCase(applicationCode))
                .findFirst().orElseThrow(() -> FranchiseException.notFound("Application not found in the franchise: " + applicationCode));
        return sheet(franchiseId, app, agentUserId, deals.history(tenantId, franchiseId, app, agentUserId), LocalDate.now(clock));
    }

    @Override
    public MyDeals mine(String tenantId, String agentUserId) {
        LocalDate today = LocalDate.now(clock);
        Map<String, List<AgentDeal>> byDeal = new LinkedHashMap<>();
        for (AgentDeal d : deals.forAgent(tenantId, agentUserId)) {
            byDeal.computeIfAbsent(d.franchiseId() + "|" + d.applicationCode(), k -> new java.util.ArrayList<>()).add(d);
        }
        List<DealSheet> sheets = byDeal.values().stream()
                .map(h -> sheet(h.get(0).franchiseId(), h.get(0).applicationCode(), agentUserId, h, today)).toList();
        List<com.railcab.franchise.domain.commission.LedgerEntry> earnings = ledger.entries(tenantId,
                new LedgerQueryUseCase.Query(null, CommissionParty.AGENT, agentUserId, null, null, null), new Paging.Query(0, RECENT_EARNINGS)).items();
        return new MyDeals(sheets, settings, earnings);
    }

    private DealSheet sheet(String franchiseId, String app, String agentUserId, List<AgentDeal> history, LocalDate today) {
        return new DealSheet(franchiseId, app, agentUserId, AgentDealRules.inEffectOn(history, today).orElse(null),
                AgentDealRules.upcoming(history, today), history);
    }

    /** The franchise, only when the caller owns it; a missing one and one owned by someone else are answered alike. */
    private FranchiseView requireOwned(String tenantId, String callerUserId, String franchiseId) {
        FranchiseView franchise = franchises.find(tenantId, franchiseId).orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        if (callerUserId == null || !callerUserId.equals(franchise.ownerUserId())) {
            throw FranchiseException.notFound("Franchise not found: " + franchiseId);
        }
        return franchise;
    }

    private static BigDecimal money(BigDecimal value, BigDecimal fallback, String what) {
        BigDecimal v = value == null ? fallback : value;
        if (v.signum() < 0 || v.stripTrailingZeros().scale() > SCALE) {
            throw FranchiseException.invalid(what + " must be zero or more with at most two decimals");
        }
        return v.setScale(SCALE, java.math.RoundingMode.UNNECESSARY);
    }

    private static String percent(int bp) {
        return BigDecimal.valueOf(bp, 2).stripTrailingZeros().toPlainString() + "%";
    }
}
