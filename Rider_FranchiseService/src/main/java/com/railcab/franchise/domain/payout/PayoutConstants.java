package com.railcab.franchise.domain.payout;

/** Fixed values of payouts: audit subjects and the idempotency key prefix of payouts asked of the wallet. */
public final class PayoutConstants {

    /** Audit subject of an older Franchise payout request (shadow mode). */
    public static final String REQUEST_SUBJECT = "PAYOUT_REQUEST";
    /** Audit subject of a payout asked of the wallet. */
    public static final String WALLET_PAYOUT_SUBJECT = "WALLET_PAYOUT";
    /** Audit action of a payout asked for. */
    public static final String REQUESTED_ACTION = "PAYOUT_REQUESTED";
    /** Prefix of the idempotency key made for a payout whose caller sent none. */
    public static final String IDEMPOTENCY_PREFIX = "franchise-payout:";

    private PayoutConstants() {
    }
}
