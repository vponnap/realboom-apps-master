package com.railcab.config.city.model;

/** Whether a city takes bookings. Separate from {@code active}, which says whether the city row is in use at all. */
public enum CityServiceStatus {
    /** Bookings are taken. */
    LIVE,
    /** Temporarily no bookings. */
    PAUSED,
    /** Announced, not taking bookings yet. */
    COMING_SOON
}
