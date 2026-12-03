package com.rider.admin.ridedispute.adapter.in.web;

/** Paths of the ops dispute API (privileges RIDE_DISPUTE_LIST and RIDE_DISPUTE_UPDATE in privilege.json). */
public final class RideDisputeWebConstants {

    private RideDisputeWebConstants() {
    }

    /** Base path of the dispute queue. */
    public static final String DISPUTES_PATH = "/api/v1/admin/rides/disputes";
    /** One disputed ride, relative to {@link #DISPUTES_PATH}. */
    public static final String DISPUTE_PATH = "/{rideId}";
    /** Default page size as request-parameter text. */
    public static final String DEFAULT_PAGE_SIZE = "20";
}
