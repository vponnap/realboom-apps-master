package com.rider.locationservice.location.heartbeat;

/** Port to the service that owns driver operational status (Dispatch). */
public interface DriverStatusGateway {

    /**
     * Asks the status owner to mark the driver OFFLINE if, and only if, they are currently AVAILABLE.
     *
     * @param driverId the silent driver
     * @return the outcome; a refusal by the status owner maps to {@link StaleDriverOutcome#UNAVAILABLE}
     * @throws com.railcab.resilient.DownstreamUnavailableException if the status owner cannot answer at all
     *         (timeout, repeated failure, open circuit, overload); callers should stop the current batch
     */
    StaleDriverOutcome markOfflineIfAvailable(String driverId);
}
