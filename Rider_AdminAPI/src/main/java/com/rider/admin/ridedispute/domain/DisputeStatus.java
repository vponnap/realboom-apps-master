package com.rider.admin.ridedispute.domain;

/** Dispute state of a ride as RideService stores it ({@code ride_requests.dispute_status}). */
public enum DisputeStatus {
    OPEN,
    RESOLVED_ACCEPTED,
    RESOLVED_ADJUSTED,
    RESOLVED_REFUNDED
}
