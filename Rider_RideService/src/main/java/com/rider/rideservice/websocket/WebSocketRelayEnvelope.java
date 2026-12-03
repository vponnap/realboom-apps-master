package com.rider.rideservice.websocket;

/**
 * Wire shape published on the {@code ride-ws-relay} Redis pub/sub channel by
 * {@link WebSocketRelayPublisher} and consumed by {@link WebSocketRelayListener}.
 * {@code payloadJson} is kept as an already-serialized JSON string (rather than re-typing the
 * original payload here) so this envelope stays agnostic to which of the four STOMP producers
 * (RideEventPublisher/ChatService/CallSignalingService/DriverLocationRelayService) it came from.
 */
public record WebSocketRelayEnvelope(String destination, String payloadJson) {
}
