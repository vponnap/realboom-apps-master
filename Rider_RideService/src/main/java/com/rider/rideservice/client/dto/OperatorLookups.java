package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Answers of the two operator lookups. */
public final class OperatorLookups {

    private OperatorLookups() {
    }

    /**
     * UAM's answer: the organization's model (DIRECT or FRANCHISE) on a day, and the IANA zone its days are counted in (null from an
     * older UAM).
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OperatingModelAnswer(String organizationId, String date, String model, String timeZone) {

        /** An answer without a time zone. */
        public OperatingModelAnswer(String organizationId, String date, String model) {
            this(organizationId, date, model, null);
        }
    }

    /** Rider_FranchiseService's answer: the franchise covering a place, {@code covered} false when none does. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OperatorAnswer(boolean covered, String franchiseId, String code, String heldLocationId) {
    }
}
