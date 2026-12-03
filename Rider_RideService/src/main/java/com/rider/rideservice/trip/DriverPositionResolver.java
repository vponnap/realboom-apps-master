package com.rider.rideservice.trip;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.dto.DriverPosition;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.trip.dto.LocationFixRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Picks the position a trip check uses (contract section 7.1): Location's latest ping of the ride's driver when it is no
 * older than {@code maxAgeSeconds}, else the driver app's own fix when that is, else none. A Location outage is not an
 * error here: it simply means Location gives no position, and the client fix (or none) is used. Must be called outside
 * any database transaction (it makes an HTTP call).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DriverPositionResolver {

    private final LocationServiceClient locationServiceClient;
    private final Clock clock;

    public ResolvedPosition resolve(RideRequestEntity ride, LocationFixRequest fix, int maxAgeSeconds) {
        Instant now = clock.instant();
        Optional<ResolvedPosition> fromLocation = fromLocation(ride, now, maxAgeSeconds);
        if (fromLocation.isPresent()) {
            return fromLocation.get();
        }
        return fromClient(fix, now, maxAgeSeconds).orElseGet(ResolvedPosition::none);
    }

    private Optional<ResolvedPosition> fromLocation(RideRequestEntity ride, Instant now, int maxAgeSeconds) {
        if (ride.getDriverId() == null) {
            return Optional.empty();
        }
        Optional<DriverPosition> position;
        try {
            position = locationServiceClient.getDriverPosition(ride.getDriverId(), ride.getTenantId());
        } catch (DownstreamUnavailableException e) {
            log.warn("Location unavailable ({}) for ride {}; using the driver app's fix if any", e.reason(), ride.getId());
            return Optional.empty();
        }
        return position
                .filter(p -> p.timestampMs() != null)
                .flatMap(p -> fresh(Instant.ofEpochMilli(p.timestampMs()), now, maxAgeSeconds)
                        .map(age -> new ResolvedPosition(p.lat(), p.lng(), PositionSource.LOCATION, age)));
    }

    private Optional<ResolvedPosition> fromClient(LocationFixRequest fix, Instant now, int maxAgeSeconds) {
        if (fix == null || fix.lat() == null || fix.lng() == null) {
            return Optional.empty();
        }
        return CapturedAtParser.parse(fix.capturedAt(), clock.getZone())
                .flatMap(capturedAt -> fresh(capturedAt, now, maxAgeSeconds))
                .map(age -> new ResolvedPosition(fix.lat(), fix.lng(), PositionSource.CLIENT, age));
    }

    /** The age in whole seconds when {@code takenAt} is fresh enough, empty when too old or too far in the future. */
    private static Optional<Long> fresh(Instant takenAt, Instant now, int maxAgeSeconds) {
        if (takenAt.isAfter(now.plus(TripConstants.FIX_CLOCK_SKEW))) {
            return Optional.empty();
        }
        long age = Math.max(0, Duration.between(takenAt, now).toSeconds());
        return age <= maxAgeSeconds ? Optional.of(age) : Optional.empty();
    }
}
