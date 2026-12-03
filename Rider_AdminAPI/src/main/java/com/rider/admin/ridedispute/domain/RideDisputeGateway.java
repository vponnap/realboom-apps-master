package com.rider.admin.ridedispute.domain;

/** Port to the owner of ride data (RideService) for the dispute queue. */
public interface RideDisputeGateway {

    /** Rides of the caller's organization in the given dispute state, newest first. */
    DisputedRidePage findDisputes(DisputeStatus status, int page, int size);

    /** Settles a dispute and returns the ride as RideService now holds it. */
    DisputedRide resolve(ResolveDisputeCommand command);
}
