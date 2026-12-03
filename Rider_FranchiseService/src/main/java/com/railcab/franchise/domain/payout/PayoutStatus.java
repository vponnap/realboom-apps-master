package com.railcab.franchise.domain.payout;

/** Where a payout request is: REQUESTED, then APPROVED or REJECTED; both ends are final. Approval records a decision only, it pays nothing. */
public enum PayoutStatus {
    REQUESTED,
    APPROVED,
    REJECTED
}
