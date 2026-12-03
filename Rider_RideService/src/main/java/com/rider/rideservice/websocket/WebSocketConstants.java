package com.rider.rideservice.websocket;

import java.time.Duration;

/** Fixed values of the cross-instance WebSocket relay. */
public final class WebSocketConstants {

    /** Redis pub/sub channel that fans ride events out to every instance's STOMP clients. */
    public static final String RELAY_CHANNEL = "ride-ws-relay";

    /** Destination prefix served by the in-process simple broker (see WebSocketConfig). */
    public static final String BROKER_PREFIX = "/topic";

    /** Names (and thread-name prefixes) of the relay's ordered listeners. */
    public static final String RELAY_LISTENER_NAME = "ws-relay";
    public static final String SIGNALING_LISTENER_NAME = "ws-signaling";

    /** Thread-name prefix of the Redis subscription threads. */
    public static final String SUBSCRIPTION_THREAD_PREFIX = "ride-redis-sub-";

    /** How long shutdown waits for queued relay messages to be delivered. */
    public static final Duration LISTENER_SHUTDOWN_WAIT = Duration.ofSeconds(5);

    private WebSocketConstants() {
    }
}
