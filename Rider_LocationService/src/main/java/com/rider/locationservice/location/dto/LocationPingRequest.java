package com.rider.locationservice.location.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** Raw GPS ping from a driver's device. */
@Data
public class LocationPingRequest {

    @NotNull
    @DecimalMin(value = "-90.0")
    @DecimalMax(value = "90.0")
    private Double latitude;

    @NotNull
    @DecimalMin(value = "-180.0")
    @DecimalMax(value = "180.0")
    private Double longitude;

    /** Epoch millis the ping was captured at. Defaults to server receive time if omitted. */
    private Long timestamp;

    /** Reported GPS accuracy in meters — smaller means more trustworthy. Optional. */
    private Double accuracyMeters;

    /** Reported speed in km/h. Optional, informational only — not used by the filter itself. */
    private Double speedKmh;

    /** Reported heading in degrees (0-360). Optional, informational only. */
    private Double heading;
}
