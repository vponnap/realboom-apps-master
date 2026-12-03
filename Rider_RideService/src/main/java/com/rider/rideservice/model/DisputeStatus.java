package com.rider.rideservice.model;

/**
 * Dispute state of a ride completed without the customer's approval (column {@code dispute_status}; null = no dispute).
 * Names are stored and part of the ops API: never rename them.
 */
public enum DisputeStatus {
    /** Waiting for operations; a wallet ride is not settled while its dispute is open. */
    OPEN,
    /** Operations kept the fare as charged. */
    RESOLVED_ACCEPTED,
    /** Operations set another fare. */
    RESOLVED_ADJUSTED,
    /** Operations waived the fare (0 for a cash or wallet ride not yet paid). */
    RESOLVED_REFUNDED
}
