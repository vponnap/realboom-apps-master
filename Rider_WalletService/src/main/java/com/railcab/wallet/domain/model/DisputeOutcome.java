package com.railcab.wallet.domain.model;

/** How a dispute was resolved. */
public enum DisputeOutcome {
    /** No money moves. */
    REJECTED,
    /** The disputed posting is reversed. */
    REVERSED,
    /** Cash a staff member holds is removed from their books as a loss. */
    WRITTEN_OFF
}
