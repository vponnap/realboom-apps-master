package com.rider.locationservice.location.heartbeat;

/** What Dispatch reported when asked to take a silent driver offline. */
public enum StaleDriverOutcome {
    /** The driver was AVAILABLE and is now OFFLINE. */
    MARKED_OFFLINE,
    /** The driver was already OFFLINE or SUSPENDED. */
    ALREADY_OFFLINE,
    /** The driver is OFFERED, BUSY or ON_TRIP and must not be touched. */
    ACTIVE,
    /** Dispatch does not know this driver. */
    UNKNOWN,
    /** Dispatch could not be reached or answered with an error; try again next sweep. */
    UNAVAILABLE
}
