package com.rider.dispatchservice.dispatch.model;

/** How many drivers are offered a ride at once. */
public enum DispatchMode {
    /** Offer the ride to the top {@code batchSize} drivers simultaneously (default). */
    BROADCAST,
    /** Offer the ride to one driver at a time (effective batch size 1). */
    SEQUENTIAL
}
