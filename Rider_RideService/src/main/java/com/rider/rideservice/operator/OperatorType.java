package com.rider.rideservice.operator;

/** Who operates a ride: the organization itself or one of its franchises (docs/OPERATING_MODEL_DESIGN.md, section 4). */
public enum OperatorType {
    /** A DIRECT organization runs the ride itself; the operator id is the organization id. */
    ORGANIZATION,
    /** A FRANCHISE organization's franchise covering the pickup city runs the ride; the operator id is the franchise id. */
    FRANCHISE
}
