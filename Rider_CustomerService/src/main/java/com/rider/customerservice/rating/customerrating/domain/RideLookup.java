package com.rider.customerservice.rating.customerrating.domain;

import java.util.Optional;

/** Port: reads a ride from its owner, Rider_RideService. */
public interface RideLookup {

    /**
     * @param callerCredential the caller's own credential, forwarded so Ride limits the read to the caller's organization
     * @return the ride, or empty when Ride does not know it (for this caller)
     * @throws com.railcab.resilient.DownstreamUnavailableException when Ride cannot answer (never an empty result)
     */
    Optional<RatedRide> find(String rideId, String callerCredential);
}
