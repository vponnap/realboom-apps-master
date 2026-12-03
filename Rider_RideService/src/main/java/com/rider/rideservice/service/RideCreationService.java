package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.dto.CreateRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.VehicleTypeCodes;
import com.rider.rideservice.security.TenantAccess;
import com.rider.rideservice.serviceability.PickupCity;
import com.rider.rideservice.serviceability.RideServiceabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Orchestrates ride creation. Deliberately NOT transactional: the Location (route) and Pricing
 * (fare) HTTP calls happen first ({@link RideFareQuoter}), holding no database connection, and only then does
 * {@link RideService#createRideWithFare} open the short transaction that persists the ride.
 * <p>
 * Degradation is explicit, not hidden inside the clients: a Location or Pricing outage
 * ({@link DownstreamUnavailableException}) is logged with its reason by the quoter and ride creation proceeds
 * with no route data / no estimated fare.
 * <p>
 * Before those calls the pickup city is resolved and the location refusals are applied
 * ({@link RideServiceabilityService}); the city goes to Pricing with the estimate and is stored on the ride. Pricing's
 * {@code pickupAllowed=false} is checked once the estimate is back.
 */
@Service
@RequiredArgsConstructor
public class RideCreationService {

    private final RideService rideService;
    private final RideFareQuoter fareQuoter;
    private final RideServiceabilityService serviceability;

    /**
     * @throws com.rider.rideservice.shared.exception.RideConflictException if the customer already has an active ride
     * @throws com.rider.rideservice.serviceability.RideNotServiceableException if the booking is refused for its
     *         location (only when {@code ride.serviceability.enforce} is on)
     */
    public RideRequestEntity createRide(CreateRideRequest req) {
        String vehicleType = VehicleTypeCodes.normalize(req.vehicleType());
        // Fail fast before spending two HTTP calls; re-checked inside the persisting transaction.
        rideService.requireNoActiveRide(req.customerId());
        PickupCity pickupCity = serviceability.checkBooking(req.pickupLat(), req.pickupLng(),
                req.dropLat(), req.dropLng(), TenantAccess.stamp());

        RideFareQuote quote = fareQuoter.quote(new RideFareQuery(req.pickupLat(), req.pickupLng(),
                req.dropLat(), req.dropLng(), vehicleType, req.promoCode(), req.customerId(), pickupCity.cityCode()));
        serviceability.checkEstimate(pickupCity, quote.estimate());
        return rideService.createRideWithFare(req, quote.estimatedFare(), quote.distanceKm(),
                pickupCity.cityCode(), pickupCity.operator());
    }
}
