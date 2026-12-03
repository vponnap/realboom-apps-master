package com.rider.admin.ridedispute.domain;

/** Fixed limits of the ride dispute queue. */
public final class RideDisputeConstants {

    private RideDisputeConstants() {
    }

    /** Page size used when the caller asks for none. */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** Largest page RideService serves for the dispute list. */
    public static final int MAX_PAGE_SIZE = 100;
    /** Longest resolution note RideService stores ({@code dispute_note VARCHAR(500)}). */
    public static final int NOTE_MAX_LENGTH = 500;
    /** Queue shown when no status filter is given. */
    public static final DisputeStatus DEFAULT_STATUS = DisputeStatus.OPEN;

    /* Messages of a rejected resolution (shown to the admin UI). */
    public static final String RIDE_ID_REQUIRED = "rideId is required";
    public static final String NOTE_REQUIRED = "A note is required to resolve a dispute";
    public static final String NOTE_TOO_LONG = "The note must be at most " + NOTE_MAX_LENGTH + " characters";
    public static final String FINAL_FARE_REQUIRED = "finalFare is required to adjust the fare";
    public static final String FINAL_FARE_NEGATIVE = "finalFare must not be negative";
    public static final String RESOLUTION_REQUIRED = "resolution is required";
}
