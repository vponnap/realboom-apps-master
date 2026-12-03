package com.rider.rideservice.signaling;

import java.time.Duration;

/** Fixed values for the ride-call signaling socket. */
public final class SignalingConstants {

    /** Redis pub/sub channel every instance subscribes to for cross-instance signaling relay. */
    public static final String RELAY_CHANNEL = "ride-signal-relay";

    /** Redis set of user ids currently in a ride's room; suffix is the ride id. */
    public static final String ROOM_KEY_PREFIX = "ride:signal:room:";

    /** Safety expiry so a crashed instance cannot leave a ride's room membership behind forever. */
    public static final Duration ROOM_TTL = Duration.ofHours(2);

    public static final String TYPE_JOINED = "joined";
    public static final String TYPE_PEER_JOINED = "peer_joined";
    public static final String TYPE_PEER_DISCONNECTED = "peer_disconnected";

    /** Socket path the signaling handler is served at (the gateway forwards it unchanged). */
    public static final String HANDLER_PATH = "/api/v1/ride/ws-signal/**";
    /** Session attributes set when a participant joins. */
    public static final String ATTR_RIDE_ID = "rideId";
    public static final String ATTR_USER_ID = "userId";

    private SignalingConstants() {
    }
}
