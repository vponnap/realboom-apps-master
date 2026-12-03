package com.rider.locationservice.location.repository;

/**
 * Stores everything one accepted location ping changes, in a single round trip: the filter anchor, the H3 cell
 * membership and the driver's cell pointer, the last-known-position hash and the heartbeat.
 */
public interface DriverPingWriter {

    /** Applies the ping atomically. Throws if the store cannot be reached; nothing is partly written. */
    void write(DriverPingWrite ping);
}
