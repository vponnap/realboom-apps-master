package com.railcab.franchise.application;

import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;

/**
 * Books a posted ledger event as one Wallet SALE journal with every party's share (docs/OPERATING_MODEL_DESIGN.md, section 6).
 * Called by the internal ledger posting when the sale says how it was paid and {@code franchise.sales-journal.enabled} is on.
 */
public interface SaleJournalUseCase {

    /** What became of the sale. */
    enum Outcome {
        /** Booked now, or booked before under the same event id. */
        BOOKED,
        /** The event was reversed: nothing to book. */
        REVERSED,
        /**
         * Wallet could not be reached: the sale is in the outbox and will be booked by the relay. NOT booked yet; the caller keeps
         * the sale unpaid and retries (a retry answers BOOKED once Wallet has it).
         */
        QUEUED
    }

    /**
     * @param appCode     the wallet app the sale belongs to (the posting's vertical)
     * @param requestType the kind of sale (the posting's event type: RIDE_COMPLETED, MARRIAGE_CONFIRMED ...)
     * @throws SaleRefusedException when the wallet refuses for good; the ledger event has then been reversed
     */
    Outcome book(String tenantId, String eventId, String appCode, String requestType, WalletPosting.SaleSource source, String payerUserId);

    /**
     * As {@link #book(String, String, String, String, WalletPosting.SaleSource, String)}, with how a CASH sale reached the provider
     * ({@code channel}: CASH, or UPI to the provider's own UPI id), kept in the Wallet journal's metadata. Null: no channel.
     */
    default Outcome book(String tenantId, String eventId, String appCode, String requestType, WalletPosting.SaleSource source,
                         String payerUserId, String channel) {
        return book(tenantId, eventId, appCode, requestType, source, payerUserId);
    }

    /**
     * Gives back in Wallet what a refund took off a booked sale: the refund's own ledger entries (stored by
     * {@link CommissionLedgerUseCase#reversePart}) are the parts, so the wallet and the ledger always say the same. Idempotent on the
     * refund event id.
     *
     * @param appCode the wallet app the sale belongs to
     * @throws SaleRefusedException when the wallet refuses for good (a person already spent their share); the ledger keeps the
     *         refund, and the caller may try again once the person's wallet allows it
     */
    default void refund(String tenantId, String saleEventId, String refundEventId, String appCode) {
        throw new UnsupportedOperationException("Sale refunds are not supported");
    }
}
