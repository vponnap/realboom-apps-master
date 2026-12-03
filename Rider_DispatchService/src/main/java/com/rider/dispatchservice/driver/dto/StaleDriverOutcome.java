package com.rider.dispatchservice.driver.dto;

/** Result of asking Dispatch to take a silent (heartbeat-lost) driver offline. */
public enum StaleDriverOutcome {
    /** The driver was AVAILABLE and is now OFFLINE. */
    MARKED_OFFLINE,
    /** The driver was already OFFLINE or SUSPENDED. */
    ALREADY_OFFLINE,
    /** The driver is OFFERED, BUSY or ON_TRIP and was left untouched. */
    ACTIVE,
    /** No such driver in Dispatch. */
    UNKNOWN
}
