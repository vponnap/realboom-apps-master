package com.rider.dispatchservice.client.dto;

import com.rider.dispatchservice.shared.VehicleTypeCodes;
import lombok.Data;
import lombok.NoArgsConstructor;

import com.rider.dispatchservice.shared.money.Money;

/**
 * Shape returned by the Ride service's GET /rides/{rideId} endpoint, as assumed by
 * this service. See README.md for the full assumed contract.
 */
@Data
@NoArgsConstructor
public class RideDetails {
    private String id;
    private String status;
    private Double pickupLat;
    private Double pickupLng;
    private String customerId;
    private String pickupAddress;
    private String dropAddress;
    private Double dropLat;
    private Double dropLng;
    /** Estimated fare as {code, value}; a legacy bare number is read exactly in the configured currency (never a double). */
    private Money estimatedFare;
    /** Route distance in km from pickup to drop, null when the route could not be computed at booking. */
    private Double distanceKm;
    private String paymentMethod;
    /** Vehicle-type code; the Ride service sends a code or a display name, both are read as the code. */
    private String vehicleType;

    public void setVehicleType(String value) {
        this.vehicleType = VehicleTypeCodes.normalize(value);
    }
    /** Driver currently assigned to the ride, null while it is still searching. */
    private String driverId;
}
