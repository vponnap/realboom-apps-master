package com.railcab.franchise.domain.subscription;

/**
 * A period's charge. CHARGED: Wallet booked the sale. QUEUED: posted to the ledger but Wallet could not be reached; the sale outbox
 * books it later and the cashback job confirms it. FAILED: Wallet refused it for good.
 */
public enum ChargeStatus {
    CHARGED, QUEUED, FAILED
}
