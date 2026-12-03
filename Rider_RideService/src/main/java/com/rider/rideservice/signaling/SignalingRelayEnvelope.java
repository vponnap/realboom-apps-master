package com.rider.rideservice.signaling;

/** Wire shape published on {@link SignalingConstants#RELAY_CHANNEL}. */
public record SignalingRelayEnvelope(String rideId, String fromUserId, SignalingMessage message) {
}
