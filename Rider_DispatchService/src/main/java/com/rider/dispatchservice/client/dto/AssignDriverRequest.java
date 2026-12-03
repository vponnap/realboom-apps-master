package com.rider.dispatchservice.client.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body of Ride's {@code POST /rides/{rideId}/assign-driver}: {@code {driverId, pickupDistanceKm}}.
 * {@code pickupDistanceKm} is the accepted driver's distance to the pickup when offered (Ride uses it for the long
 * pickup fee); it is left out when unknown (offers recorded before the distance was stored).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AssignDriverRequest {
    private String driverId;
    private Double pickupDistanceKm;
}
