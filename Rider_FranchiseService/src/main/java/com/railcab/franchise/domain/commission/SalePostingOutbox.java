package com.railcab.franchise.domain.commission;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Port to the sale posting outbox (docs/FRANCHISE_PLAN.md, step 11): paid sales that could not be booked in Wallet because it was
 * unreachable, delivered later by a relay. One row per (organization, event id). Every statement that names one row filters on the
 * organization.
 */
public interface SalePostingOutbox {

    /** A sale waiting to be booked: what {@code SaleJournalUseCase.book} needs to book it again from the ledger. */
    record QueuedSale(String id, String tenantId, String eventId, String appCode, String requestType, WalletPosting.SaleSource source,
                      String payerUserId, int attempts, String channel) {

        /**
         * A sale without a collection channel (every sale except a direct cash or UPI collection).
         */
        public QueuedSale(String id, String tenantId, String eventId, String appCode, String requestType,
                          WalletPosting.SaleSource source, String payerUserId, int attempts) {
            this(id, tenantId, eventId, appCode, requestType, source, payerUserId, attempts, null);
        }
    }

    /** Stores the sale unless it is already queued (same organization and event id): then nothing changes. */
    void enqueue(QueuedSale sale, Instant now);

    /** Claims up to {@code max} due sales under a lease, so two instances never deliver the same sale at once. */
    List<QueuedSale> claimDue(int max, Instant now, Duration lease);

    /** Closes the event's row (if any) with a final status. */
    void close(String tenantId, String eventId, SaleOutboxStatus status, Instant now, String reason);

    /** Releases a claimed row for another attempt at {@code nextAttemptAt}. */
    void retryLater(String tenantId, String id, int attempts, Instant nextAttemptAt, String error);

    /** How many sales are waiting (for the health signal and the log). */
    long pendingCount();
}
