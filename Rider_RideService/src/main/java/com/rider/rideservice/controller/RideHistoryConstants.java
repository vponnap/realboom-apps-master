package com.rider.rideservice.controller;

/** Paging rules of {@code GET /api/v1/ride/rides/history} (newest first, capped page size). */
public final class RideHistoryConstants {

    /** Largest page a caller may ask for; bigger sizes are capped to this. */
    public static final int MAX_PAGE_SIZE = 100;
    /** Smallest page size; zero or negative sizes are raised to this. */
    public static final int MIN_PAGE_SIZE = 1;
    /** Default page size when the caller sends none. */
    public static final String DEFAULT_PAGE_SIZE = "20";
    /** Newest booking first. */
    public static final String SORT_CREATED_AT = "createdAt";
    /** Tie-breaker so rows with the same creation time keep a stable order across pages. */
    public static final String SORT_ID = "id";

    private RideHistoryConstants() {
    }
}
