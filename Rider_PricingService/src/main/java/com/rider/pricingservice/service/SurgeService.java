package com.rider.pricingservice.service;

import com.rider.pricingservice.domain.SurgeSettingsEmbeddable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Computes a surge multiplier from a pending-requests-vs-available-drivers signal, using
 * the active FareConfig's surge thresholds. Ported from the monolith's
 * booking.service.SurgeService, with one scope reduction: Pricing does not own driver
 * geo-lookup or ride-queue state (that's the Location/Driver and Ride services in the
 * target architecture) — so instead of querying GeoIndex/RideRequestRepository directly,
 * this takes the driver/pending-request counts as parameters, supplied by whichever
 * caller (Location or Ride service) already has that signal.
 *
 * Deliberately conservative: if surge isn't explicitly configured (maxSurgeMultiplier
 * &lt;= 1.0) or no supply/demand signal was supplied, this always returns 1.0 — a true
 * no-op until an admin sets real thresholds and a caller supplies live counts.
 */
@Service
@Slf4j
public class SurgeService {

    public double computeMultiplier(SurgeSettingsEmbeddable settings, Integer nearbyDriverCount,
                                     Integer pendingRideRequestCount) {
        if (settings == null || settings.getMaxSurgeMultiplier() <= 1.0) {
            return 1.0;
        }
        if (nearbyDriverCount == null || pendingRideRequestCount == null) {
            return 1.0;
        }

        boolean lowSupply = nearbyDriverCount < settings.getTriggerDriverCountBelow();
        boolean highDemand = pendingRideRequestCount > settings.getTriggerRideRequestsAbove();
        if (!lowSupply && !highDemand) {
            return 1.0;
        }

        // Linear interpolation on how far demand exceeds the trigger, capped at maxSurgeMultiplier.
        double demandRatio = settings.getTriggerRideRequestsAbove() <= 0
                ? 1.0
                : (double) pendingRideRequestCount / settings.getTriggerRideRequestsAbove();
        double multiplier = 1.0 + (settings.getMaxSurgeMultiplier() - 1.0) * Math.min(demandRatio, 1.0);
        double capped = Math.min(multiplier, settings.getMaxSurgeMultiplier());

        log.debug("Surge: drivers={}, pending={}, multiplier={}", nearbyDriverCount, pendingRideRequestCount, capped);
        return capped;
    }
}
