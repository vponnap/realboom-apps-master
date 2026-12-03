package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.client.dto.RouteResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Prices a trip before a ride is saved: the route from Location first (Pricing needs distance and duration), then the
 * estimate from Pricing. Used by an instant booking ({@link RideCreationService}) and by a scheduled ride, at scheduling
 * and, when it still has no fare, at activation ({@link ScheduledRideService}).
 * <p>
 * Makes HTTP calls, so callers invoke it outside any database transaction. Degradation is explicit: a Location
 * outage or a missing route gives a distance-less estimate, a Pricing outage ({@link DownstreamUnavailableException})
 * gives no estimate; both are logged with their reason and never thrown.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RideFareQuoter {

    private final LocationServiceClient locationServiceClient;
    private final PricingServiceClient pricingServiceClient;

    /** Route plus estimate for {@code query}; never throws for a Location or Pricing outage. */
    public RideFareQuote quote(RideFareQuery query) {
        Optional<RouteResponse> route = resolveRoute(query);
        PricingEstimateResponse estimate = resolveEstimate(query, route);
        return new RideFareQuote(estimate, estimate != null ? estimate.estimatedFare() : null,
                route.map(RouteResponse::distanceKm).orElse(null));
    }

    private Optional<RouteResponse> resolveRoute(RideFareQuery query) {
        try {
            Optional<RouteResponse> route = locationServiceClient.getRoute(
                    query.pickupLat(), query.pickupLng(), query.dropLat(), query.dropLng());
            if (route.isEmpty()) {
                log.warn("Quoting the ride without route data (Location found no route)");
            }
            return route;
        } catch (DownstreamUnavailableException e) {
            log.warn("Quoting the ride without route data (Location unavailable: {})", e.reason());
            return Optional.empty();
        }
    }

    private PricingEstimateResponse resolveEstimate(RideFareQuery query, Optional<RouteResponse> route) {
        try {
            return pricingServiceClient.estimate(new PricingEstimateRequest(
                    query.pickupLat(), query.pickupLng(), query.dropLat(), query.dropLng(),
                    route.map(RouteResponse::distanceKm).orElse(0.0),
                    route.map(RouteResponse::durationMinutes).orElse(0.0),
                    query.vehicleType(), null, query.promoCode(), query.customerId(), query.cityCode()));
        } catch (DownstreamUnavailableException e) {
            log.warn("Proceeding without a pricing estimate for the ride (Pricing unavailable: {})", e.reason());
            return null;
        }
    }
}
