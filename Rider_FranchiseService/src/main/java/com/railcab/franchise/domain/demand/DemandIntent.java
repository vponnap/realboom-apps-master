package com.railcab.franchise.domain.demand;

/** What a person asking for a place wants there. */
public enum DemandIntent {
    /** Wants to use the service there. */
    CUSTOMER,
    /** Wants to work there (drive, deliver, sell). */
    PROVIDER,
    /** Wants to run the franchise there: the strongest planning signal. */
    PARTNER
}
