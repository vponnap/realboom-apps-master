package com.rider.rideservice.trip;

import com.railcab.configclient.city.GeoMath;
import com.rider.rideservice.config.TripLocationSettings;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import org.springframework.http.HttpStatus;

/**
 * The arrival and completion distance rules of contract section 7.2, as a pure function of the position, the target
 * point and the city's settings. No state, no I/O.
 * <ul>
 *   <li>Position known and the target point known: farther than the radius refuses only when enforced
 *       ({@code RIDE_NOT_AT_PICKUP} 422 for arrival, {@code EARLY_DROP_CONFIRMATION_REQUIRED} 409 for completion);
 *       a position always wins over an override reason.</li>
 *   <li>No usable position and enforced: the city must allow overrides ({@code RIDE_LOCATION_OVERRIDE_NOT_ALLOWED}
 *       otherwise) and the driver must give a reason ({@code RIDE_LOCATION_REQUIRED} otherwise); with both it proceeds,
 *       flagged as overridden.</li>
 *   <li>Not enforced: always proceeds; a reason given without a position is still recorded.</li>
 * </ul>
 */
public final class TripLocationRules {

    /** Which point the driver must be near. */
    public enum Target { PICKUP, DROP }

    private static final double METERS_PER_KM = 1000.0;

    private TripLocationRules() {
    }

    /**
     * @param distanceMeters the driver's distance to the target, null when either point is unknown
     * @param radiusMeters   the city's radius for this target
     * @param overridden     true when the driver proceeds without a position on the strength of a reason
     * @param refusal        the error to answer with, null when the action may proceed
     */
    public record Result(Integer distanceMeters, int radiusMeters, boolean overridden, RideRuleException refusal) {
        public boolean refused() {
            return refusal != null;
        }
    }

    public static Result check(Target target, ResolvedPosition position, Double targetLat, Double targetLng,
                               TripLocationSettings settings, LocationOverrideReason overrideReason) {
        int radius = target == Target.PICKUP ? settings.arrivalRadiusMeters() : settings.completionRadiusMeters();
        if (position.known()) {
            Integer distance = distanceMeters(position.lat(), position.lng(), targetLat, targetLng);
            if (distance != null && distance > radius && settings.enforce()) {
                return new Result(distance, radius, false, tooFar(target, distance, radius));
            }
            return new Result(distance, radius, false, null);
        }
        if (!settings.enforce()) {
            return new Result(null, radius, overrideReason != null, null);
        }
        if (!settings.overrideAllowed()) {
            return new Result(null, radius, false, new RideRuleException(HttpStatus.UNPROCESSABLE_ENTITY,
                    RideErrorCodes.RIDE_LOCATION_OVERRIDE_NOT_ALLOWED,
                    "Your current location is needed and cannot be skipped in this city. Turn on location and try again."));
        }
        if (overrideReason == null) {
            return new Result(null, radius, false, new RideRuleException(HttpStatus.UNPROCESSABLE_ENTITY,
                    RideErrorCodes.RIDE_LOCATION_REQUIRED,
                    "Your current location is not available. Turn on location, or choose a reason to continue."));
        }
        return new Result(null, radius, true, null);
    }

    /** Whole meters between the two points, null when either is unknown. */
    public static Integer distanceMeters(Double lat1, Double lng1, Double lat2, Double lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) {
            return null;
        }
        return (int) Math.round(GeoMath.haversineKm(lat1, lng1, lat2, lng2) * METERS_PER_KM);
    }

    private static RideRuleException tooFar(Target target, int distance, int radius) {
        if (target == Target.PICKUP) {
            return new RideRuleException(HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_NOT_AT_PICKUP,
                    "You are " + distance + " m from the pickup point; arrive within " + radius + " m.", distance, radius);
        }
        return new RideRuleException(HttpStatus.CONFLICT, RideErrorCodes.EARLY_DROP_CONFIRMATION_REQUIRED,
                "You are " + distance + " m from the drop point; ask the rider to confirm ending the trip here.",
                distance, radius);
    }
}
