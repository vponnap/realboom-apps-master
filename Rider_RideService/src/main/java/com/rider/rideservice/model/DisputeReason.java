package com.rider.rideservice.model;

/** Why a ride's dispute was opened (column {@code dispute_reason}). Stored names: never rename them. */
public enum DisputeReason {
    /** The customer did not answer the early-drop request in time and the city escalates unanswered requests. */
    EARLY_DROP_TIMEOUT,
    /** The customer pressed 2 on the automated early-drop confirmation call. */
    EARLY_DROP_DISPUTED_BY_CALL,
    /** The driver completed the trip without a usable position, on the strength of a location-override reason. */
    COMPLETED_WITH_OVERRIDE
}
