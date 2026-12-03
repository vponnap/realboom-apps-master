package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ViewFormat;
import java.math.BigDecimal;
import com.railcab.wallet.application.view.CashHandoverSummary;
import com.railcab.wallet.application.view.CashHandoverView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.CashHandover;
import com.railcab.wallet.domain.model.CashHandoverStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.CashHandoverRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Cash a staff member collected is handed over in two steps so it is always accounted for: the person asks (and can
 * never ask for more than they hold), then an administrator confirms receipt, which posts the settlement, or rejects.
 */
@Service
public class CashHandoverUseCase {

    private final CashHandoverRepository handovers;
    private final AccountRepository accounts;
    private final AdminLedgerUseCase ledger;
    private final IdempotencyService idempotency;
    private final Clock clock;

    public CashHandoverUseCase(CashHandoverRepository handovers, AccountRepository accounts, AdminLedgerUseCase ledger,
                               IdempotencyService idempotency, Clock clock) {
        this.handovers = handovers;
        this.accounts = accounts;
        this.ledger = ledger;
        this.idempotency = idempotency;
        this.clock = clock;
    }

    /** The person's cash in hand, what is already waiting, what they may still ask for, and their requests. */
    public CashHandoverSummary mine(CallerIdentity agent) {
        requireUser(agent);
        Money inHand = cashInHand(agent.tenantId(), agent.userId());
        Money pending = handovers.pendingTotal(agent.tenantId(), agent.userId());
        List<CashHandoverView> items = handovers.listByCollector(agent.tenantId(), agent.userId(), WalletApplicationConstants.CASH_HANDOVER_LIST_LIMIT).stream()
                .map(CashHandoverView::of).toList();
        return new CashHandoverSummary(ViewFormat.amount(inHand), ViewFormat.amount(pending), ViewFormat.amount(inHand.minus(pending)), items);
    }

    /** Asks to hand over {@code amount}. A repeat with the same key returns the earlier request. */
    public CashHandoverView request(CallerIdentity agent, String idempotencyKey, BigDecimal requested, String note) {
        requireUser(agent);
        String key = idempotency.requireKey(idempotencyKey);
        Money amount = Inputs.positiveAmount(requested);
        var earlier = handovers.findByKey(agent.tenantId(), agent.userId(), key);
        if (earlier.isPresent()) {
            return CashHandoverView.of(earlier.get());
        }
        Money available = cashInHand(agent.tenantId(), agent.userId()).minus(handovers.pendingTotal(agent.tenantId(), agent.userId()));
        if (amount.greaterThan(available)) {
            throw Inputs.invalid("You can hand over at most " + text(available) + " (what you hold, less what is already waiting)");
        }
        CashHandover created = new CashHandover(UUID.randomUUID(), agent.tenantId(), agent.userId(), amount, clean(note),
                CashHandoverStatus.PENDING, key, clock.instant(), null, null, null, null, null);
        if (!handovers.insert(created)) {
            return handovers.findByKey(agent.tenantId(), agent.userId(), key).map(CashHandoverView::of).orElseThrow();
        }
        return CashHandoverView.of(created);
    }

    /** The person withdraws their own pending request. */
    public CashHandoverView cancel(CallerIdentity agent, String id) {
        requireUser(agent);
        CashHandover h = require(agent.tenantId(), id);
        if (!h.collectorUserId().equals(agent.userId())) {
            throw new WalletDomainException(WalletErrorCode.NOT_FOUND, "Cash handover not found");
        }
        return decide(h, CashHandoverStatus.CANCELLED, agent.userId(), null, null, null);
    }

    /** An organization's requests in a status (PENDING when none is given). */
    public List<CashHandoverView> list(CallerIdentity admin, String status) {
        CashHandoverStatus wanted = status == null || status.isBlank() ? CashHandoverStatus.PENDING
                : Inputs.requiredEnum(CashHandoverStatus.class, status, "status");
        return handovers.listByStatus(admin.tenantId(), wanted, WalletApplicationConstants.CASH_HANDOVER_LIST_LIMIT).stream().map(CashHandoverView::of).toList();
    }

    /** Confirms the cash reached the organization: posts the settlement for the amount and marks the request confirmed. */
    public CashHandoverView confirm(CallerIdentity admin, String id, String appCode, String note, String correlationId) {
        CashHandover h = require(admin.tenantId(), id);
        if (h.status() != CashHandoverStatus.PENDING) {
            throw Inputs.invalid("This request is already " + h.status().name().toLowerCase());
        }
        String app = Inputs.required(appCode, "appCode");
        if (h.amount().greaterThan(cashInHand(h.tenantId(), h.collectorUserId()))) {
            throw Inputs.invalid("The person now holds less than this request; reject it and ask them to request again");
        }
        // The settlement is keyed by the request, so a retry after a failure posts it once and finishes the job.
        var journal = ledger.settleCash(admin, WalletApplicationConstants.CASH_HANDOVER_KEY_PREFIX + h.id(), correlationId,
                new WalletCommands.SettleCash(h.collectorUserId(), app, h.amount().value(), clean(note)));
        return decide(h, CashHandoverStatus.CONFIRMED, admin.userId(), clean(note), app, UUID.fromString(journal.journalId()));
    }

    /** An administrator does not accept the request; a reason is required. */
    public CashHandoverView reject(CallerIdentity admin, String id, String reason) {
        CashHandover h = require(admin.tenantId(), id);
        return decide(h, CashHandoverStatus.REJECTED, admin.userId(), Inputs.required(reason, "reason"), null, null);
    }

    private CashHandoverView decide(CashHandover h, CashHandoverStatus status, String by, String note, String app, UUID journalId) {
        if (!handovers.decide(h.id(), status, by, clock.instant(), note, app, journalId)) {
            // Someone decided it first: report how it ended rather than deciding twice.
            CashHandover current = handovers.findById(h.tenantId(), h.id()).orElse(h);
            if (current.status() == status) {
                return CashHandoverView.of(current);
            }
            throw Inputs.invalid("This request is already " + current.status().name().toLowerCase());
        }
        return CashHandoverView.of(handovers.findById(h.tenantId(), h.id()).orElse(h));
    }

    private CashHandover require(String tenantId, String id) {
        return handovers.findById(tenantId, Inputs.pathId(id, "Cash handover"))
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Cash handover not found"));
    }

    private Money cashInHand(String tenantId, String userId) {
        return accounts.find(AccountKey.party(tenantId, AccountType.COLLECTOR_CASH, userId)).map(a -> a.balance()).orElse(Money.ZERO);
    }

    private static void requireUser(CallerIdentity caller) {
        if (caller.service()) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "A user token is required");
        }
    }

    private static String clean(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }

    private static String text(Money money) {
        return money.value().toPlainString();
    }
}
