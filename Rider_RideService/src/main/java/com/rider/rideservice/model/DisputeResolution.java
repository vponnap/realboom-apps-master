package com.rider.rideservice.model;

import java.util.Locale;
import java.util.Optional;

/** What operations decide for an open dispute ({@code PATCH /api/v1/internal/admin/rides/{rideId}/dispute}). */
public enum DisputeResolution {
    /** Keep the fare as charged. */
    ACCEPT(DisputeStatus.RESOLVED_ACCEPTED),
    /** Charge another fare ({@code finalFare} required). */
    ADJUST(DisputeStatus.RESOLVED_ADJUSTED),
    /** Charge nothing (fare 0 for a cash or wallet ride that is not paid yet). */
    REFUND(DisputeStatus.RESOLVED_REFUNDED);

    private final DisputeStatus resultingStatus;

    DisputeResolution(DisputeStatus resultingStatus) {
        this.resultingStatus = resultingStatus;
    }

    /** The dispute status this resolution leaves the ride in. */
    public DisputeStatus resultingStatus() {
        return resultingStatus;
    }

    /** Case-insensitive parse; empty for a blank or unknown value. */
    public static Optional<DisputeResolution> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(value.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
