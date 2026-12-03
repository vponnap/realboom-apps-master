package com.rider.rideservice.model;

/**
 * Ride lifecycle states per HLD §4.2:
 * CREATED → SEARCHING → DRIVER_ASSIGNED → DRIVER_ACCEPTED → DRIVER_ARRIVING →
 * DRIVER_AT_PICKUP → RIDE_STARTED → RIDE_COMPLETED → PAYMENT_PENDING →
 * PAYMENT_COMPLETED → CLOSED
 *
 * Failure states: CANCELLED, EXPIRED, NO_DRIVER, PAYMENT_FAILED.
 * SCHEDULED is an additional pre-CREATED state for scheduled rides awaiting activation.
 * EARLY_DROP_REQUESTED sits beside RIDE_STARTED: the driver asked to end the trip away from the drop point and waits for
 * the customer (accept -> RIDE_COMPLETED, decline -> back to RIDE_STARTED; a timeout applies ride.earlyDrop.timeoutAction).
 */
public enum RideStatus {
    SCHEDULED,
    CREATED,
    SEARCHING,
    DRIVER_ASSIGNED,
    DRIVER_ACCEPTED,
    DRIVER_ARRIVING,
    DRIVER_AT_PICKUP,
    RIDE_STARTED,
    EARLY_DROP_REQUESTED,
    RIDE_COMPLETED,
    PAYMENT_PENDING,
    PAYMENT_COMPLETED,
    CLOSED,
    CANCELLED,
    EXPIRED,
    NO_DRIVER,
    PAYMENT_FAILED
}
