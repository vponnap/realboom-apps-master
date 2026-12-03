package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.client.dto.RouteResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.shared.Money;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.TripConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The fare a driver completion (normal or accepted early drop) charges: the ride's {@code estimatedFare}. A ride booked
 * while Pricing was down has none; for it the fare is quoted again here, from the ride's pickup, drop, vehicle type and
 * city (the stored route distance, else Location's route, exactly as {@code RideCreationService} builds the request).
 * <p>
 * Makes HTTP calls, so it must be called <b>before</b> the ride lock and any transaction. When no fare can be found the
 * completion is refused with 409 {@code RIDE_FARE_UNAVAILABLE}; an administrator then completes the ride with a fare
 * through the admin path ({@code AdminRideService.forceComplete}), which never comes here.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TripFareResolver {

    private final PricingServiceClient pricingServiceClient;
    private final LocationServiceClient locationServiceClient;

    /**
     * @return the ride's estimate when it has one, else a fresh Pricing quote (scaled like every stored amount)
     * @throws RideRuleException 409 {@code RIDE_FARE_UNAVAILABLE} when the ride has no estimate and Pricing is unavailable
     *         or answers without a fare
     */
    public BigDecimal chargeableFare(RideRequestEntity ride) {
        if (ride.getEstimatedFare() != null) {
            return ride.getEstimatedFare();
        }
        BigDecimal quoted = requote(ride);
        if (quoted == null || quoted.signum() < 0) {
            log.warn("Ride {} has no estimate and Pricing could not quote one; completion refused", ride.getId());
            throw fareUnavailable();
        }
        // The waiting charge was fixed at start but could not be folded into an estimate the ride did not have: add it now,
        // so the fare charged matches the waitingCharge the apps show.
        BigDecimal waiting = ride.getWaitingCharge();
        if (waiting != null && waiting.signum() > 0) {
            quoted = quoted.add(waiting);
        }
        log.info("Ride {} had no estimate; re-quoted {} from Pricing at completion", ride.getId(), quoted);
        return Money.scale(quoted);
    }

    /** True when {@link #chargeableFare} had to quote the fare (the ride has no estimate). */
    public static boolean needsRequote(RideRequestEntity ride) {
        return ride.getEstimatedFare() == null;
    }

    /** 409 {@code RIDE_FARE_UNAVAILABLE}. */
    public static RideRuleException fareUnavailable() {
        return new RideRuleException(HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE,
                TripConstants.MSG_FARE_UNAVAILABLE);
    }

    /** 409 {@code RIDE_FARE_UNAVAILABLE} for a payment (cash, wallet) of a ride that has no fare at all. */
    public static RideRuleException noFareToCollect() {
        return new RideRuleException(HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE,
                TripConstants.MSG_NO_FARE_TO_COLLECT);
    }

    private BigDecimal requote(RideRequestEntity ride) {
        Optional<RouteResponse> route = ride.getDistanceKm() == null ? route(ride) : Optional.empty();
        Double distanceKm = ride.getDistanceKm() != null ? ride.getDistanceKm()
                : route.map(RouteResponse::distanceKm).orElse(0.0);
        Double durationMinutes = route.map(RouteResponse::durationMinutes).orElse(0.0);
        String vehicleType = ride.getVehicleType();
        try {
            PricingEstimateResponse estimate = pricingServiceClient.estimate(new PricingEstimateRequest(
                    ride.getPickupLat(), ride.getPickupLng(), ride.getDropLat(), ride.getDropLng(),
                    distanceKm, durationMinutes, vehicleType, null, null, ride.getCustomerId(), ride.getCityCode()));
            return estimate != null ? estimate.estimatedFare() : null;
        } catch (DownstreamUnavailableException e) {
            log.warn("Pricing unavailable ({}) re-quoting the fare of ride {}", e.reason(), ride.getId());
            return null;
        }
    }

    /** Location's route for a ride stored without a distance; empty when Location cannot answer (quoted without it). */
    private Optional<RouteResponse> route(RideRequestEntity ride) {
        try {
            return locationServiceClient.getRoute(ride.getPickupLat(), ride.getPickupLng(),
                    ride.getDropLat(), ride.getDropLng());
        } catch (DownstreamUnavailableException e) {
            log.warn("Location unavailable ({}) re-quoting the fare of ride {}; quoting without a route",
                    e.reason(), ride.getId());
            return Optional.empty();
        }
    }
}
