package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Port the ledger depends on to enforce period-close (BR-005/BR-050) and to keep cost layers in
 * step with every posting — implemented by the valuation module (backed by {@code CostLayer}/
 * {@code AccountingPeriod}). Standard dependency inversion: ledger owns the interface, valuation
 * provides the adapter.
 */
public interface CostingPort {

    record PeriodCheckResult(boolean open, String reasonIfClosed) {
        public static PeriodCheckResult permit() {
            return new PeriodCheckResult(true, null);
        }

        public static PeriodCheckResult closed(String reason) {
            return new PeriodCheckResult(false, reason);
        }
    }

    PeriodCheckResult checkPeriodOpen(String legalEntityId, LocalDate effectiveDate);

    /**
     * Creates/updates a cost layer for a receipt-shaped movement. A {@code null unitCost} is a
     * no-op — a movement without a caller-supplied cost simply isn't costed yet (no cost engine can
     * resolve one out of nothing; see LedgerService's class comment on this being caller-supplied
     * in this phase).
     */
    void onReceipt(String legalEntityId, String itemId, String siteId, BigDecimal quantity, BigDecimal unitCost,
            String serial, String movementId, String actorId);

    /** Consumes cost layers for an issue-shaped movement, in the item/entity's configured method order (BR-051). */
    void onIssue(String legalEntityId, String itemId, BigDecimal quantity, String serial, String movementId,
            String actorId);
}
