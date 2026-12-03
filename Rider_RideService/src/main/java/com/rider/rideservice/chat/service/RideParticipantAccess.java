package com.rider.rideservice.chat.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.security.AuthPrincipal;
import org.springframework.security.access.AccessDeniedException;

/**
 * Shared ownership check for ride-participant-scoped channels: a ride's chat, call-signaling,
 * and (as of the driver-location relay) live-location channel are only accessible to that
 * ride's own customer or assigned driver (plus, for reads, an ADMIN ops/support role). This is
 * new relative to the monolith (see ChatService javadoc) — neither booking.chat.ChatController/
 * ChatService nor CallController checked that the caller was actually a participant in the ride
 * before acting.
 *
 * Made public (was package-private to {@code chat.service}) so
 * {@code com.rider.rideservice.location.service.DriverLocationRelayService} can reuse the same
 * ownership derivation instead of duplicating it — see that class for how it further narrows
 * "participant" down to "the ride's assigned driver specifically".
 */
public final class RideParticipantAccess {

    private RideParticipantAccess() {
    }

    /**
     * @param allowAdminReadOnly whether the ADMIN role may access this operation even though
     *                           it is not a ride participant (used for chat history reads;
     *                           never for sending a message or for call signaling, which must
     *                           be one of the two actual parties on the call).
     * @return the caller's role with respect to this ride: "CUSTOMER", "DRIVER", or "ADMIN".
     */
    public static String resolveRole(RideRequestEntity ride, AuthPrincipal principal, boolean allowAdminReadOnly) {
        return resolveRole(ride.getCustomerId(), ride.getDriverId(), principal, allowAdminReadOnly);
    }

    /** Same as {@link #resolveRole(RideRequestEntity, AuthPrincipal, boolean)}, from the ride's two participant ids. */
    public static String resolveRole(String customerId, String driverId, AuthPrincipal principal, boolean allowAdminReadOnly) {
        String userId = principal == null ? null : principal.userId();
        if (userId != null && userId.equals(customerId)) {
            return "CUSTOMER";
        }
        if (userId != null && userId.equals(driverId)) {
            return "DRIVER";
        }
        if (allowAdminReadOnly && principal != null && "ADMIN".equals(principal.role())) {
            return "ADMIN";
        }
        throw new AccessDeniedException("You are not a participant in this ride.");
    }
}
