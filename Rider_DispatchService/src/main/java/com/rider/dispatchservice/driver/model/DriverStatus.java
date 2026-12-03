package com.rider.dispatchservice.driver.model;

/**
 * Driver operational status per HLD §4.3. Replaces the monolith's separate
 * DriverStatus{ACTIVE,INACTIVE} + isDriverOnline boolean pair with a single
 * richer state machine, since this service is exactly the "operational
 * status" owner in the new architecture.
 *
 * OFFLINE    -> driver app closed / not accepting rides
 * AVAILABLE  -> online and eligible to receive ride offers
 * OFFERED    -> currently holding at least one pending ride offer
 * BUSY       -> accepted a ride, not yet actively en-route (transient)
 * ON_TRIP    -> actively driving an assigned ride (state itself owned by Ride service;
 *               mirrored here for fast matching filters)
 * SUSPENDED  -> disabled by ops/admin, never eligible for offers
 */
public enum DriverStatus {
    OFFLINE,
    AVAILABLE,
    OFFERED,
    BUSY,
    ON_TRIP,
    SUSPENDED
}
