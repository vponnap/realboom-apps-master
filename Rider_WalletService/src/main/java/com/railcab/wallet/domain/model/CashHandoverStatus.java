package com.railcab.wallet.domain.model;

/** Where a cash handover request stands. */
public enum CashHandoverStatus {
    /** Asked for; not yet decided. Counts against the person's cash in hand. */
    PENDING,
    /** An administrator confirmed receipt; the settlement was posted. */
    CONFIRMED,
    /** An administrator did not accept it. */
    REJECTED,
    /** The person withdrew it before it was decided. */
    CANCELLED
}
