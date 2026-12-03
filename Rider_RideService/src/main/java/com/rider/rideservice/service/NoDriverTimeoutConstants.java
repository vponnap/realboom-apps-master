package com.rider.rideservice.service;

/** Fixed values of the no-driver timeout ({@link NoDriverTimeoutService}). */
public final class NoDriverTimeoutConstants {

    /** State-machine event SEARCHING -> NO_DRIVER (also the lifecycle row's event name). */
    public static final String LIFECYCLE_EVENT = "no_driver_found";

    /** Lifecycle metadata key: the timeout that applied, in seconds. */
    public static final String METADATA_TIMEOUT_SECONDS = "timeoutSeconds";

    /** Most rides one sweep looks at; the rest wait for the next run (every few seconds). */
    public static final int SWEEP_BATCH = 200;

    /** Text of the NO_DRIVER frame; the customer app shows its own wording. */
    public static final String FRAME_MESSAGE = "No driver accepted the ride in time.";

    private NoDriverTimeoutConstants() {
    }
}
