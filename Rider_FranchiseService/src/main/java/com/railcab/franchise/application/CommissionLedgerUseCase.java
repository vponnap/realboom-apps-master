package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.railcab.franchise.domain.commission.CommissionBreakdown;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;

/**
 * The commission ledger in shadow mode: payments are shared and recorded so the figures can be compared with the manual
 * ones, but nothing is paid out. Other services post events through the internal ledger endpoint
 * ({@code InternalLedgerController}), which calls this interface.
 */
public interface CommissionLedgerUseCase {

    /**
     * What to share.
     *
     * @param eventId       the id of the business event; posting the same event again stores nothing new
     * @param vertical      the application code the payment belongs to; its commission plan is chosen by it and {@code occurredOn}
     * @param gross         the amount paid (GST-inclusive or not, as the plan says)
     * @param partyRefs     who each party is (for example OWNER to the owner's user id); a party without one is booked under its own name
     * @param referralBasisPoints a percentage referral rate to use; 0 means "use the referral plan in force, else the default setting"; used only when {@code partyRefs} names a REFERRER
     * @param cityCode      the city of the franchise, used to find the city-level rules; may be null
     * @param cashbackEarned false when the member did not meet the plan cashback condition that day
     */
    record PostCommand(String tenantId, String franchiseId, String eventId, String eventType, String vertical, BigDecimal gross,
                       String currency, LocalDate occurredOn, Map<CommissionParty, String> partyRefs, int referralBasisPoints,
                       String cityCode, boolean cashbackEarned) {

        /** A command with no city and cashback earned. */
        public PostCommand(String tenantId, String franchiseId, String eventId, String eventType, String vertical, BigDecimal gross,
                           String currency, LocalDate occurredOn, Map<CommissionParty, String> partyRefs, int referralBasisPoints) {
            this(tenantId, franchiseId, eventId, eventType, vertical, gross, currency, occurredOn, partyRefs, referralBasisPoints, null, true);
        }
    }

    /**
     * @param entries   the entries stored by this call (empty when the event was posted before)
     * @param duplicate true when nothing was stored because the event had already been posted
     */
    record Posting(CommissionBreakdown breakdown, List<LedgerEntry> entries, boolean duplicate) {
    }

    /** Shares the payment by the plan in force on the day and records one entry per non-zero share. */
    Posting post(PostCommand command);

    /**
     * Undoes every entry of an event with reversing entries (negative amounts). Reversing twice stores nothing new.
     *
     * @return the reversing entries stored by this call
     */
    List<LedgerEntry> reverse(String tenantId, String eventId);

    /**
     * @param entries   the refunding entries of this refund (negative amounts), stored now or before
     * @param duplicate true when the refund had been stored before and nothing new was stored
     */
    record PartReversal(List<LedgerEntry> entries, boolean duplicate) {
    }

    /**
     * Gives back part (or all) of an event after a refund, every party's share in proportion (RefundSplit), under its own event id
     * ({@code refundEventId}), each entry naming the original it undoes. Repeating the same refund event id stores nothing new.
     *
     * @param currency the refund's currency; must be the event's
     * @throws com.railcab.franchise.domain.FranchiseException NOT_FOUND when the event has no entries, INVALID when the refund is
     *         in another currency or more than the event has left
     */
    PartReversal reversePart(String tenantId, String eventId, String refundEventId, BigDecimal amount, String currency);

    /** What each party has in total for the franchise. */
    Map<CommissionParty, BigDecimal> totals(String tenantId, String franchiseId);
}
