package com.rider.rideservice.location.service;

import com.rider.rideservice.activeride.ActiveRideLookupService;
import com.rider.rideservice.activeride.RideAccessSnapshot;
import com.rider.rideservice.chat.service.RideParticipantAccess;
import com.rider.rideservice.location.dto.DriverLocationPingRequest;
import com.rider.rideservice.location.dto.DriverLocationUpdate;
import com.rider.rideservice.location.dto.RideLastLocation;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.DriverNearbyService;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Ride-scoped live driver-location relay — closes the HLD real-time-architecture gap where
 * {@code DRIVER_LOCATION_UPDATED} is listed as a WebSocket event customers should receive live,
 * but nothing actually forwarded a moving driver's position to the one rider watching a specific
 * ride.
 *
 * This is deliberately NOT a change to Location service and NOT Ride polling Location:
 * - Rider_LocationService already stores every driver's GPS pings in Redis via the driver app's
 *   own separate {@code POST /location/drivers/{driverId}/ping} call — that flow is untouched,
 *   unrelated, and still the source of truth for the dispatch/nearby-search geo index.
 * - This is a second, ride-scoped channel: while a specific ride is active, the driver app ALSO
 *   pings this service directly (in addition to, not instead of, its Location ping) so the one
 *   customer watching this ride gets a live position over the WebSocket topic they're already
 *   subscribed to (`/topic/rides/{rideId}`, sibling `/topic/rides/{rideId}/location` — same
 *   sibling-topic convention as chat/call, see RideEventPublisher / ChatService / CallSignalingService).
 * - Purely an in-memory relay for the duration of the WebSocket session: nothing here is
 *   persisted to Postgres. Writing high-frequency GPS pings to the relational store would defeat
 *   the exact data-volume reasoning that put Location's own store in Redis in the first place.
 *
 * Mirrors the chat/call precedent's shape exactly (REST-inbound send action, ownership derived
 * from the authenticated JWT principal via {@link RideParticipantAccess}, broadcast via
 * {@link WebSocketRelayPublisher} onto a sibling per-ride topic) — the one addition is that
 * publishing here is restricted to the ride's assigned driver specifically, not "either
 * participant" the way chat is.
 * <p>
 * The one thing kept is the latest position per ride, for at most two minutes in this service's Redis
 * ({@link RideLastLocationStore}), so the public trip-tracking page can show the car without calling Location.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverLocationRelayService {

    /**
     * Location tracking is operationally relevant for a wider window than calling
     * (CallSignalingService.CALL_ELIGIBLE_STATUSES stops at DRIVER_AT_PICKUP, since there's no
     * reason to ring the rider once the trip has started) — the rider still wants to see the
     * car moving on the map during the trip itself, so this window additionally includes
     * RIDE_STARTED. It stops there: once the ride is RIDE_COMPLETED/PAYMENT_PENDING/etc. there
     * is nothing left to track.
     */
    private static final Set<RideStatus> LOCATION_RELAY_ELIGIBLE_STATUSES = EnumSet.of(
            RideStatus.DRIVER_ASSIGNED,
            RideStatus.DRIVER_ACCEPTED,
            RideStatus.DRIVER_ARRIVING,
            RideStatus.DRIVER_AT_PICKUP,
            RideStatus.RIDE_STARTED,
            RideStatus.EARLY_DROP_REQUESTED
    );

    private final ActiveRideLookupService activeRideLookupService;
    private final WebSocketRelayPublisher webSocketRelayPublisher;
    private final RideLastLocationStore lastLocationStore;
    private final Clock clock;
    private final DriverNearbyService driverNearbyService;

    /**
     * @throws AccessDeniedException if the caller is not the ride's assigned driver (a customer,
     *         an ADMIN, or a driver assigned to a *different* ride are all rejected — only the
     *         one driver actually assigned to this ride may publish).
     * @throws BookingException if the ride is outside the tracking-relevant status window.
     * @throws com.rider.rideservice.shared.exception.NotFoundException if there is no such ride for this caller.
     *
     * <p>The ride's participants and status come from a short cache ({@link ActiveRideLookupService}, a few seconds,
     * cleared on every lifecycle change) rather than a database read on every ping.
     */
    public DriverLocationUpdate relay(String rideId, AuthPrincipal principal, DriverLocationPingRequest request) {
        RideAccessSnapshot ride = activeRideLookupService.loadRideAccess(rideId);
        String role = RideParticipantAccess.resolveRole(ride.customerId(), ride.driverId(), principal,
                /* allowAdminReadOnly */ false);
        if (!"DRIVER".equals(role)) {
            throw new AccessDeniedException("Only the ride's assigned driver may publish location updates.");
        }
        if (!LOCATION_RELAY_ELIGIBLE_STATUSES.contains(ride.status())) {
            throw new BookingException(
                    "Location relay is only available while the driver is assigned through an active trip (current status: "
                            + ride.status() + ").");
        }

        DriverLocationUpdate update = new DriverLocationUpdate(
                rideId, request.lat(), request.lng(), request.headingDegrees(), request.speedKmh(),
                LocalDateTime.now());
        webSocketRelayPublisher.relay("/topic/rides/" + rideId + "/location", update);
        // Kept for the public trip-tracking page (ride:lastloc:{rideId}, 120 s); best-effort, never fails the relay.
        lastLocationStore.save(rideId, new RideLastLocation(request.lat(), request.lng(), request.headingDegrees(),
                clock.millis(), ride.driverId()));
        // "Driver is near you": once per ride, decided from the cached snapshot; never fails the relay.
        driverNearbyService.onDriverPing(ride, request.lat(), request.lng());
        log.debug("Relayed driver location for rideId={} driverId={}", rideId, ride.driverId());
        return update;
    }
}
