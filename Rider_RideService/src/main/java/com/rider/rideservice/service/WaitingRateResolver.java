package com.rider.rideservice.service;

import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.WaitingRateResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * The waiting charge per minute snapshotted when the driver arrives, from Pricing's fare card for the ride's city and
 * vehicle type. Makes an HTTP call, so it is called before the ride lock and transaction. Never blocks the driver's
 * arrival: when Pricing is down, refuses, or answers without a rate, the rate is 0 (no waiting charge for this ride)
 * and a warning is logged.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WaitingRateResolver {

    private final PricingServiceClient pricingServiceClient;

    /** The rate (scale 4, never negative); 0 when Pricing cannot answer. */
    public BigDecimal rateFor(RideRequestEntity ride) {
        try {
            WaitingRateResponse response = pricingServiceClient.waitingRate(ride.getCityCode(), ride.getVehicleType());
            if (response == null || response.waitingChargePerMin() == null) {
                log.warn("Pricing gave no waiting rate for ride {}; waiting is free for this ride", ride.getId());
                return WaitingCharges.rateSnapshot(null);
            }
            return WaitingCharges.rateSnapshot(response.waitingChargePerMin());
        } catch (RuntimeException e) {
            // DownstreamUnavailableException (outage) or a 4xx refusal: the arrival goes ahead without a waiting charge.
            log.warn("Waiting rate unavailable for ride {} ({}); waiting is free for this ride", ride.getId(),
                    e.getMessage());
            return WaitingCharges.rateSnapshot(null);
        }
    }
}
