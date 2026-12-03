package com.rider.rideservice.chat.service;

import com.rider.rideservice.chat.dto.CallEventMessage;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.Set;

/**
 * In-ride call *signaling* relay — ported from the monolith's booking.chat.CallController.
 * Read carefully: the monolith does NOT implement WebRTC SDP offer/answer/ICE-candidate
 * exchange. Its "call" feature is a much simpler in-app-calling invite/answer/decline/end
 * handshake broadcast over STOMP (plus FCM for backgrounded apps) — the actual audio path is
 * out of band (a regular telephony call placed by the client once the invite is accepted, or
 * a client-side VoIP SDK the monolith never wires media for). This service ports exactly that
 * signaling relay; it does not add — and deliberately does not attempt — any TURN/STUN media
 * relay infrastructure, since the monolith never had any for this microservice to inherit.
 * If real WebRTC media relay is wanted later, that is new infrastructure (a TURN/STUN
 * deployment) this service does not currently own and is out of scope for this port.
 *
 * Adaptations from the monolith:
 * - Topic naming: the monolith published to per-user topics (`/topic/driver.{driverId}`,
 *   `/topic/customer.{userId}`) because it had no per-ride topic. This service already has a
 *   per-ride STOMP topic (`/topic/rides/{rideId}`, see RideEventPublisher) that both the rider
 *   and driver app are expected to already be subscribed to for lifecycle events — so call
 *   events are published to the sibling topic `/topic/rides/{rideId}/call` instead, discoverable
 *   the same way chat is (`/topic/rides/{rideId}/chat`), rather than reintroducing a
 *   per-user topic convention this service doesn't otherwise have.
 * - Ownership: the monolith trusted a client-supplied `callerRole`/`declinerRole`/etc. in the
 *   request body with no check against who was actually calling. This service derives the
 *   actor's role from the authenticated JWT principal against the ride's own
 *   customerId/driverId (see RideParticipantAccess) — an ADMIN/ops principal is not allowed to
 *   participate in call signaling (unlike chat reads), since a call only ever has two real
 *   parties.
 * - FCM push fan-out (IRideNotificationService) is NOT ported — no notification-service
 *   dependency exists in this microservice; delivery is via the STOMP topic only. A
 *   backgrounded app missing the invite is an accepted gap here, same as for chat.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CallSignalingService {

    /**
     * Calls are only meaningful while the driver is still on the way to / waiting at pickup —
     * once the trip has actually started there's no operational need to relay a call invite.
     * Mirrors the monolith's DRIVER_ASSIGNED/EN_ROUTE/ARRIVED window, translated to this
     * service's own RideStatus names (DRIVER_ASSIGNED through DRIVER_AT_PICKUP).
     */
    private static final Set<RideStatus> CALL_ELIGIBLE_STATUSES = EnumSet.of(
            RideStatus.DRIVER_ASSIGNED,
            RideStatus.DRIVER_ACCEPTED,
            RideStatus.DRIVER_ARRIVING,
            RideStatus.DRIVER_AT_PICKUP
    );

    private final RideRequestRepository rideRequestRepository;
    private final WebSocketRelayPublisher webSocketRelayPublisher;

    /**
     * Broadcasts a call-invite event on /topic/rides/{rideId}/call.
     * @throws NotFoundException if no ride exists with this id.
     * @throws org.springframework.security.access.AccessDeniedException if the caller is not
     *         a participant (customerId/driverId) in this ride.
     * @throws BookingException if the ride is outside {@link #CALL_ELIGIBLE_STATUSES}.
     */
    public void initiateCall(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = loadRide(rideId);
        String actorRole = RideParticipantAccess.resolveRole(ride, principal, false);
        if (!CALL_ELIGIBLE_STATUSES.contains(ride.getStatus())) {
            throw new BookingException("Calling is only available while the driver is en route to pickup.");
        }
        publish(rideId, "call_invite", actorRole);
        log.info("Call initiated for rideId={} by role={}", rideId, actorRole);
    }

    /**
     * Broadcasts a call-declined event.
     * @throws NotFoundException if no ride exists with this id.
     * @throws org.springframework.security.access.AccessDeniedException if the caller is not
     *         a participant in this ride.
     */
    public void declineCall(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = loadRide(rideId);
        String actorRole = RideParticipantAccess.resolveRole(ride, principal, false);
        publish(rideId, "call_declined", actorRole);
        log.info("Call declined for rideId={} by role={}", rideId, actorRole);
    }

    /**
     * Broadcasts a call-answered event.
     * @throws NotFoundException if no ride exists with this id.
     * @throws org.springframework.security.access.AccessDeniedException if the caller is not
     *         a participant in this ride.
     */
    public void answerCall(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = loadRide(rideId);
        String actorRole = RideParticipantAccess.resolveRole(ride, principal, false);
        publish(rideId, "call_answered", actorRole);
        log.info("Call answered for rideId={} by role={}", rideId, actorRole);
    }

    /**
     * Broadcasts a call-ended event.
     * @throws NotFoundException if no ride exists with this id.
     * @throws org.springframework.security.access.AccessDeniedException if the caller is not
     *         a participant in this ride.
     */
    public void endCall(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = loadRide(rideId);
        String actorRole = RideParticipantAccess.resolveRole(ride, principal, false);
        publish(rideId, "call_ended", actorRole);
        log.info("Call ended for rideId={} by role={}", rideId, actorRole);
    }

    private void publish(String rideId, String event, String actorRole) {
        CallEventMessage message = CallEventMessage.builder()
                .event(event)
                .rideId(rideId)
                .actorRole(actorRole)
                .build();
        webSocketRelayPublisher.relay("/topic/rides/" + rideId + "/call", message);
    }

    private RideRequestEntity loadRide(String rideId) {
        return rideRequestRepository.findById(rideId)
                .orElseThrow(() -> new NotFoundException("Ride not found: " + rideId));
    }
}
