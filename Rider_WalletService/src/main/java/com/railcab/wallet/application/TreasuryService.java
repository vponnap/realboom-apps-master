package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ViewFormat;
import java.math.BigDecimal;
import com.railcab.wallet.application.view.TreasuryView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.TreasuryRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * The organization's issuing budget per app. Setting a budget for an app switches limiting on for it: from then on grants spend
 * from it. Only the people who may allocate decide how much; everyone who may grant is held to it.
 */
@Service
public class TreasuryService {

    private final TreasuryRepository treasury;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final Clock clock;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    public TreasuryService(TreasuryRepository treasury, AppPolicy appPolicy, IdempotencyService idempotency, Clock clock,
                           org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.treasury = treasury;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.clock = clock;
        this.tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
    }

    public TreasuryView view(CallerIdentity admin) {
        return new TreasuryView(
                treasury.balances(admin.tenantId()).stream().map(b -> new TreasuryView.Budget(b.appCode(), ViewFormat.amount(b.balance()), b.updatedAt())).toList(),
                treasury.entries(admin.tenantId(), WalletApplicationConstants.TREASURY_MOVEMENT_LIMIT).stream().map(e -> new TreasuryView.Movement(e.appCode(), e.kind().name(),
                        ViewFormat.amount(e.amount()), ViewFormat.amount(e.balanceAfter()), e.actor(), e.note(), e.createdAt())).toList());
    }

    /**
     * Adds to or removes from the budget of an app.
     *
     * @param direction ADD or REMOVE
     */
    public TreasuryView allocate(CallerIdentity admin, String idempotencyKey, String appCode, BigDecimal amount, String direction, String note) {
        String key = idempotency.requireKey(idempotencyKey);
        String app = Inputs.required(appCode, "appCode");
        Money money = Inputs.positiveAmount(amount);
        boolean increase = switch (Inputs.required(direction, "direction").toUpperCase(java.util.Locale.ROOT)) {
            case "ADD" -> true;
            case "REMOVE" -> false;
            default -> throw Inputs.invalid("direction must be ADD or REMOVE");
        };
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        if (cleanNote != null && cleanNote.length() > WalletApplicationConstants.TREASURY_MAX_NOTE) {
            throw Inputs.invalid("The note is too long");
        }
        appPolicy.requireIssuer(app);
        try {
            // Balance and movement change together or not at all; a concurrent repeat of the same key loses the unique index and is a replay.
            var changed = tx.execute(status -> treasury.change(admin.tenantId(), app, money, increase, admin.userId(), cleanNote, key, clock.instant()));
            if (changed == null || changed.isEmpty()) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        increase ? "The budget could not be changed" : "The budget cannot go below zero, and an app without a budget has nothing to remove");
            }
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // already applied by an identical request
        }
        return view(admin);
    }
}
