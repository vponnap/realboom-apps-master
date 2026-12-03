package com.rider.rideservice.trip;

import com.rider.rideservice.trip.dto.LocationFixRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the lifecycle-log metadata of a trip location check (contract section 7.2: {@code distanceMeters,
 * radiusMeters, positionSource, positionAgeSeconds, overrideReason}, always present, null when unknown) plus the
 * outcome and, when given, the override note and the fix accuracy. Pure.
 */
public final class TripLocationMetadata {

    private TripLocationMetadata() {
    }

    public static Map<String, Object> of(ResolvedPosition position, Integer distanceMeters, Integer radiusMeters,
                                         boolean enforced, LocationFixRequest fix, String outcome) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put(TripConstants.META_DISTANCE_METERS, distanceMeters);
        metadata.put(TripConstants.META_RADIUS_METERS, radiusMeters);
        metadata.put(TripConstants.META_POSITION_SOURCE, position.source().name());
        metadata.put(TripConstants.META_POSITION_AGE_SECONDS, position.ageSeconds());
        metadata.put(TripConstants.META_OVERRIDE_REASON,
                fix != null && fix.overrideReason() != null ? fix.overrideReason().name() : null);
        metadata.put(TripConstants.META_ENFORCED, enforced);
        metadata.put(TripConstants.META_OUTCOME, outcome);
        if (fix != null && fix.overrideNote() != null && !fix.overrideNote().isBlank()) {
            metadata.put(TripConstants.META_OVERRIDE_NOTE, fix.overrideNote().trim());
        }
        if (fix != null && fix.accuracyMeters() != null) {
            metadata.put(TripConstants.META_ACCURACY_METERS, fix.accuracyMeters());
        }
        return metadata;
    }
}
