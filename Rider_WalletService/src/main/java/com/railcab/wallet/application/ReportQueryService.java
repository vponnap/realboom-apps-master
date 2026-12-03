package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.view.AppSummaryRow;
import com.railcab.wallet.application.view.Overview;
import com.railcab.wallet.application.view.OverviewAppRow;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.ReconciliationRunView;
import com.railcab.wallet.application.view.SettlementCell;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * System-level position and reports (design section 10), computed from the entries on the per-app system
 * accounts and from lots x allocations.
 */
@Service
public class ReportQueryService {

    private final WalletReadPort read;
    private final WalletAppRepository apps;
    private final WalletSettings settings;

    public ReportQueryService(WalletReadPort read, WalletAppRepository apps, WalletSettings settings) {
        this.read = read;
        this.apps = apps;
        this.settings = settings;
    }

    /** Per-app figures derived from system-account entries. */
    private static final class AppFigures {
        BigDecimal issued = BigDecimal.ZERO;
        BigDecimal purchased = BigDecimal.ZERO;
        BigDecimal consumed = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        BigDecimal commission = BigDecimal.ZERO;
        BigDecimal expired = BigDecimal.ZERO;

        void add(WalletReadPort.SystemTotal t) {
            BigDecimal amount = t.amount();
            boolean debit = t.direction() == Direction.DEBIT;
            switch (t.accountType()) {
                case SYS_ISSUANCE -> issued = issued.add(debit ? amount : amount.negate());
                case SYS_PURCHASE_CLEARING -> purchased = purchased.add(debit ? amount : amount.negate());
                case SYS_COMMISSION_EXPENSE -> commission = commission.add(debit ? amount : amount.negate());
                case SYS_EXPIRED -> expired = expired.add(debit ? amount.negate() : amount);
                case SYS_APP_REVENUE -> {
                    if (!debit && (t.journalType() == JournalType.CONSUME || t.journalType() == JournalType.HOLD_CAPTURE
                            || t.journalType() == JournalType.RIDE_SETTLEMENT)) {
                        consumed = consumed.add(amount);
                    } else if (debit && t.journalType() == JournalType.REFUND) {
                        refunded = refunded.add(amount);
                    } else if (debit && t.journalType() == JournalType.REVERSAL) {
                        consumed = consumed.subtract(amount);
                    }
                }
                default -> {
                    // party accounts are not part of the per-app system figures
                }
            }
        }
    }

    /** @return the system position of one organization */
    public Overview overview(String tenantId) {
        return overview(tenantId, false);
    }

    /**
     * The organization an admin read is made for: the caller's own, or none (every organization together) when {@code allOrganizations}
     * is set, which only the platform organization may ask for. A null result must only be passed to the read-only admin queries.
     *
     * @throws com.railcab.wallet.domain.WalletDomainException FORBIDDEN when {@code allOrganizations} is asked for by anyone else
     */
    public String readTenant(String callerTenant, boolean allOrganizations) {
        if (allOrganizations) {
            TenantRules.requirePlatform(callerTenant, settings.defaultTenant());
            return null;
        }
        return callerTenant;
    }

    /**
     * The system position of one organization, or of every organization together when {@code allOrganizations} is set. The combined
     * view is read-only totals and is only for the platform organization (as with the reconciliation runs), so an organization's own
     * administrator can never see another organization's figures.
     *
     * @throws com.railcab.wallet.domain.WalletDomainException FORBIDDEN when {@code allOrganizations} is asked for by anyone else
     */
    public Overview overview(String callerTenant, boolean allOrganizations) {
        if (allOrganizations) {
            TenantRules.requirePlatform(callerTenant, settings.defaultTenant());
        }
        String tenantId = allOrganizations ? null : callerTenant;
        WalletReadPort.PartyTotals totals = read.partyTotals(tenantId);
        // driver earnings are owed to drivers (a liability); their dues are owed to the platform and are shown on their own
        Money liability = totals.customerOutstanding().plus(totals.customerHeld()).plus(totals.agentFloat())
                .plus(totals.agentEarnings()).plus(totals.driverEarnings());
        List<OverviewAppRow> perApp = new ArrayList<>();
        figures(tenantId, null, null).forEach((app, f) -> perApp.add(new OverviewAppRow(app,
                ViewFormat.amount(f.issued), ViewFormat.amount(f.purchased), ViewFormat.amount(f.consumed),
                ViewFormat.amount(f.refunded), ViewFormat.amount(f.commission), ViewFormat.amount(f.expired))));
        return new Overview(ViewFormat.amount(totals.customerOutstanding()), ViewFormat.amount(totals.customerHeld()),
                ViewFormat.amount(totals.agentFloat()), ViewFormat.amount(totals.agentEarnings()),
                ViewFormat.amount(liability), totals.customerCount(), totals.agentCount(), perApp,
                TenantRules.canRead(null, callerTenant, settings.defaultTenant()) ? read.lastReconciliation().orElse(null) : null,
                ViewFormat.amount(totals.driverEarnings()), ViewFormat.amount(totals.driverDues()));
    }

    /** @return per app: issued, purchased, consumed, refunded, commission in the window */
    public List<AppSummaryRow> appSummary(String tenantId, Instant from, Instant to) {
        List<AppSummaryRow> rows = new ArrayList<>();
        figures(tenantId, from, to).forEach((app, f) -> rows.add(new AppSummaryRow(app, ViewFormat.amount(f.issued),
                ViewFormat.amount(f.purchased), ViewFormat.amount(f.consumed), ViewFormat.amount(f.refunded),
                ViewFormat.amount(f.commission))));
        return rows;
    }

    /** @return source app x consuming app matrix of consumed credits (net of refunds) in the window */
    public List<SettlementCell> settlement(String tenantId, Instant from, Instant to) {
        return read.settlement(tenantId, from, to);
    }

    /** @return reconciliation runs, newest first */
    public PageResult<ReconciliationRunView> reconciliationRuns(String callerTenant, WalletQueryService.Paging paging) {
        // Runs cover the whole ledger of every organization, so only the platform organization may read them.
        TenantRules.requirePlatform(callerTenant, settings.defaultTenant());
        return read.reconciliationRuns(paging.page(), paging.size());
    }

    private Map<String, AppFigures> figures(String tenantId, Instant from, Instant to) {
        Map<String, AppFigures> byApp = new TreeMap<>();
        for (WalletApp app : apps.findAll()) {
            byApp.put(app.appCode(), new AppFigures());
        }
        for (WalletReadPort.SystemTotal total : read.systemTotals(tenantId, from, to)) {
            if (total.appCode() != null && total.accountType() != AccountType.SYS_ADJUSTMENT) {
                byApp.computeIfAbsent(total.appCode(), k -> new AppFigures()).add(total);
            }
        }
        return byApp;
    }
}
