package com.rider.dispatchservice.client.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Shape returned by the Location service's GET /location/drivers/nearby endpoint,
 * as assumed by this service. See README.md for the full assumed contract.
 */
@Data
@NoArgsConstructor
public class NearbyDriverLocation {
    private String driverId;
    private double latitude;
    private double longitude;
    private double distanceKm;
}
