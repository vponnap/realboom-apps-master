package com.matrimonial.api.domain;

/** Where a complaint stands. */
public enum ComplaintStatus {
    /** Waiting for the franchise to act. */
    OPEN,
    /** Passed on to HQ, by the franchise or because the franchise did not act in time. */
    ESCALATED,
    RESOLVED
}
