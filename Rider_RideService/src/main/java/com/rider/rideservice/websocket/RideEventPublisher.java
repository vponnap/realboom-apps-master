package com.rider.rideservice.websocket;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Publishes ride lifecycle events to the per-ride STOMP topic /topic/rides/{rideId}.
 * Per HLD §15: DRIVER_ASSIGNED, DRIVER_LOCATION_UPDATED (relayed from Location service —
 * not produced here), DRIVER_ARRIVED, RIDE_STARTED, RIDE_COMPLETED.
 *
 * Reconnect contract: REST (GET /rides/{rideId}) stays authoritative. A client that
 * misses events (dropped socket, backgrounded app) simply re-fetches that endpoint on
 * reconnect instead of relying on WebSocket delivery guarantees.
 *
 * Routes through {@link WebSocketRelayPublisher} rather than calling
 * {@code SimpMessagingTemplate} directly — see that class's javadoc for why (this service's
 * STOMP broker is per-instance, so a raw local broadcast would miss clients connected to a
 * different instance).
 */
@Component
@RequiredArgsConstructor
public class RideEventPublisher {

    private final WebSocketRelayPublisher webSocketRelayPublisher;

    /** Broadcasts a lifecycle event with the full optional payload (cancellation message, final fare). */
    public void publish(String rideId, String event, String status, String message, Money finalFare) {
        RideEventMessage payload = RideEventMessage.builder()
                .event(event)
                .rideId(rideId)
                .status(status)
                .message(message)
                .finalFare(finalFare)
                .build();
        webSocketRelayPublisher.relay("/topic/rides/" + rideId, payload);
    }

    /** Broadcasts a fully built event (payment status, early-drop fields ...) on the ride topic of its {@code rideId}. */
    public void publish(RideEventMessage payload) {
        webSocketRelayPublisher.relay("/topic/rides/" + payload.getRideId(), payload);
    }

    /** Convenience overload for events with no message/finalFare (most lifecycle transitions). */
    public void publish(String rideId, String event, String status) {
        publish(rideId, event, status, null, null);
    }
}
