package com.rider.rideservice.trip.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.rider.rideservice.trip.LocationOverrideReason;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /rides/{rideId}/early-drop}: the location fix of section 7.1 plus an optional reason. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EarlyDropRequest(
        @DecimalMin("-90") @DecimalMax("90") Double lat,
        @DecimalMin("-180") @DecimalMax("180") Double lng,
        Double accuracyMeters,
        String capturedAt,
        LocationOverrideReason overrideReason,
        @Size(max = 500) String overrideNote,
        @JsonPropertyDescription("Why the trip ends early (free text, e.g. what the rider said); shown to support only.")
        @Size(max = 500) String reason
) {

    /** The location part of the body. */
    public LocationFixRequest fix() {
        return new LocationFixRequest(lat, lng, accuracyMeters, capturedAt, overrideReason, overrideNote);
    }
}
