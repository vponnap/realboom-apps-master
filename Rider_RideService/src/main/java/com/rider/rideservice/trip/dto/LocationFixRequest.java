package com.rider.rideservice.trip.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.rider.rideservice.trip.LocationOverrideReason;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

/**
 * The driver app's own position fix, optional on driver-arriving, driver-arrived, start and complete (contract section
 * 7.1). The server prefers Location's latest ping when it is fresh enough, else this fix when it is, else no position.
 * Unknown fields are ignored so a newer app never breaks an older server.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LocationFixRequest(
        @JsonPropertyDescription("Latitude of the fix.")
        @DecimalMin("-90") @DecimalMax("90") Double lat,
        @JsonPropertyDescription("Longitude of the fix.")
        @DecimalMin("-180") @DecimalMax("180") Double lng,
        @JsonPropertyDescription("Reported accuracy radius of the fix, in meters (logged only).")
        Double accuracyMeters,
        @JsonPropertyDescription("When the fix was taken, ISO-8601 (with Z or an offset; zone-less text is read in the business zone).")
        String capturedAt,
        @JsonPropertyDescription("Why the driver proceeds without a usable position: GPS_UNAVAILABLE, PICKUP_PIN_WRONG, DROP_PIN_WRONG or OTHER.")
        LocationOverrideReason overrideReason,
        @JsonPropertyDescription("Free text for the override, mainly with OTHER.")
        @Size(max = 500) String overrideNote
) {

    /** A request without any fix or override. */
    public static LocationFixRequest empty() {
        return new LocationFixRequest(null, null, null, null, null, null);
    }
}
