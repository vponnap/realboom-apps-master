package com.rider.rideservice.config;

/**
 * The arrival and completion location rules of one ride's city and organization (see {@link RideSettings#tripLocation}).
 *
 * @param arrivalRadiusMeters    how close to the pickup point "arrived" must be ({@code ride.arrival.radiusMeters})
 * @param completionRadiusMeters how close to the drop point "complete" must be ({@code ride.completion.radiusMeters})
 * @param enforce                whether the rules refuse the action ({@code ride.locationCheck.enforce}); when off every
 *                               outcome is only logged
 * @param maxAgeSeconds          the oldest position still used ({@code ride.location.maxAgeSeconds})
 * @param overrideAllowed        whether a driver without a usable position may proceed with a reason
 *                               ({@code ride.locationOverride.allowed})
 */
public record TripLocationSettings(int arrivalRadiusMeters, int completionRadiusMeters, boolean enforce,
                                   int maxAgeSeconds, boolean overrideAllowed) {

    /** The catalogue defaults, used when live config is off. */
    public static TripLocationSettings defaults() {
        return new TripLocationSettings(RideSettingKeys.ARRIVAL_RADIUS_METERS_DEFAULT,
                RideSettingKeys.COMPLETION_RADIUS_METERS_DEFAULT, RideSettingKeys.LOCATION_CHECK_ENFORCE_DEFAULT,
                RideSettingKeys.LOCATION_MAX_AGE_SECONDS_DEFAULT, RideSettingKeys.LOCATION_OVERRIDE_ALLOWED_DEFAULT);
    }
}
