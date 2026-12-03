package com.rider.pricingservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FareEstimateRequest {

    private Double pickupLat;
    private Double pickupLng;
    private Double dropLat;
    private Double dropLng;

    @NotNull
    @DecimalMin(value = "0.0", message = "distanceKm must be non-negative")
    private Double distanceKm;

    @NotNull
    @DecimalMin(value = "0.0", message = "durationMinutes must be non-negative")
    private Double durationMinutes;

    @NotBlank
    private String vehicleType;

    /** Optional — minutes the driver waited beyond the free allowance (e.g. at pickup). */
    private Double waitingMinutes;

    /** Optional promo code to apply on top of the computed fare. */
    private String promoCode;

    /** Optional — required only if promoCode is supplied, for per-user usage-limit checks. */
    private String userId;

    /**
     * Optional demand/supply signals from the Location/Dispatch service, used to drive the
     * surge formula. Pricing does not own driver geo-lookup (that's Location/Driver's job) —
     * a caller that has this signal can pass it; omitting it means "no surge" (multiplier 1.0).
     */
    private Integer nearbyDriverCount;
    private Integer pendingRideRequestCount;

    /**
     * Optional city code of the ride (from Rider_RideService). When absent the city containing the pickup point is
     * used (live config only); with neither, the organization's default rate card and global settings apply.
     */
    @Size(max = 20, message = "cityCode must be at most 20 characters")
    private String cityCode;
}
