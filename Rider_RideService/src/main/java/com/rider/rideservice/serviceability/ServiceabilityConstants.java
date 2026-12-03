package com.rider.rideservice.serviceability;

/**
 * Error codes and messages of the serviceability refusals at booking. The codes are part of the API (the customer app
 * reads {@code errorCode} from the error envelope and shows its own translated text), so never rename them.
 */
public final class ServiceabilityConstants {

    /** The pickup point is in no operating city of the organization, or its city is not LIVE. */
    public static final String RIDE_NOT_SERVICEABLE = "RIDE_NOT_SERVICEABLE";
    /** The drop point is outside the pickup city and the city does not allow that ({@code ride.dropOutsideArea=BLOCK}). */
    public static final String RIDE_DROP_OUTSIDE_AREA = "RIDE_DROP_OUTSIDE_AREA";
    /** Pricing reports that pickups are not allowed at this point (a restricted zone). */
    public static final String RIDE_PICKUP_RESTRICTED = "RIDE_PICKUP_RESTRICTED";
    /** A FRANCHISE organization has no active franchise covering the pickup city (or the city is not linked to a place). */
    public static final String RIDE_AREA_NOT_SERVED = "RIDE_AREA_NOT_SERVED";

    public static final String MESSAGE_NOT_SERVICEABLE = "Rides are not available in this area yet.";
    public static final String MESSAGE_DROP_OUTSIDE_AREA = "The drop point is outside the service area of this city.";
    public static final String MESSAGE_PICKUP_RESTRICTED = "Pickups are not allowed at this location.";
    public static final String MESSAGE_AREA_NOT_SERVED = "Rides are not offered in this area yet.";

    private ServiceabilityConstants() {
    }
}
