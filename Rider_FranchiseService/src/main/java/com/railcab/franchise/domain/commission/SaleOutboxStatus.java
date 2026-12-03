package com.railcab.franchise.domain.commission;

/** Where a queued sale is in the sale posting outbox ({@link SalePostingOutbox}). */
public enum SaleOutboxStatus {
    /** Waiting for Wallet (or for its next attempt). */
    PENDING,
    /** Booked in Wallet (by the relay, or by the caller's retry). */
    DELIVERED,
    /** Wallet refused it for good; the ledger event was reversed. */
    REFUSED,
    /** The ledger event was reversed before delivery: nothing to book. */
    REVERSED
}
