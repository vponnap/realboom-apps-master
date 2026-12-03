package com.rider.rideservice.statemachine;

import com.rider.rideservice.model.RideStatus;

/**
 * One row in the ride lifecycle state machine transition table.
 * from=null represents an initial creation event — there is no prior status.
 */
public record RideTransition(RideStatus from, String event, RideStatus to) {}
