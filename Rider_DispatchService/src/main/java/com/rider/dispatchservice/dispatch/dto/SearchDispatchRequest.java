package com.rider.dispatchservice.dispatch.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import lombok.Data;

/**
 * Pickup coordinates/vehicleType are optional here — when omitted, DispatchService
 * falls back to what RideServiceClient.getRide(rideId) reports, so callers that
 * already have fresh coordinates (e.g. the rider app itself) can skip a round trip.
 */
@Data
public class SearchDispatchRequest {
    private Double pickupLat;
    private Double pickupLng;
    /** Vehicle-type code; a display name ("Cab Economy") is read as the code. */
    private String vehicleType;

    public void setVehicleType(String value) {
        this.vehicleType = VehicleTypeCodes.normalize(value);
    }
    private Double radiusKm;

    /**
     * Operating-city code of the ride (Rider_ConfigService city master, e.g. {@code HYD}); optional. When absent the
     * city is found from the pickup point. It only selects which city's dispatch settings apply.
     */
    private String cityCode;

    /**
     * Organization of the ride, set by the ride-created event consumer (which has no caller to take it from). Never
     * read from a request body: an ordinary caller organization comes from the verified token.
     */
    @JsonIgnore
    private String tenantId;
}
