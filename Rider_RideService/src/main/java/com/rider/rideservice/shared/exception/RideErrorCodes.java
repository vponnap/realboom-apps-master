package com.rider.rideservice.shared.exception;

/**
 * Machine-readable {@code errorCode} values of the trip-location, early-drop and share-link rules
 * (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md section 7). The apps branch on them and show their own translated text,
 * so they are part of the API: never rename them.
 */
public final class RideErrorCodes {

    /** The caller is not the ride's assigned driver (403). */
    public static final String RIDE_NOT_ASSIGNED_DRIVER = "RIDE_NOT_ASSIGNED_DRIVER";
    /** The caller is not the customer who booked the ride (403). */
    public static final String RIDE_NOT_RIDE_CUSTOMER = "RIDE_NOT_RIDE_CUSTOMER";
    /** The ride is not in a status that allows this action (409). */
    public static final String RIDE_INVALID_STATE = "RIDE_INVALID_STATE";
    /** "Arrived" too far from the pickup point while the check is enforced (422, with distance and radius). */
    public static final String RIDE_NOT_AT_PICKUP = "RIDE_NOT_AT_PICKUP";
    /** No usable position, the check is enforced and no override reason was given (422). */
    public static final String RIDE_LOCATION_REQUIRED = "RIDE_LOCATION_REQUIRED";
    /** No usable position, the check is enforced and the city does not allow an override (422). */
    public static final String RIDE_LOCATION_OVERRIDE_NOT_ALLOWED = "RIDE_LOCATION_OVERRIDE_NOT_ALLOWED";
    /** "Complete" too far from the drop point while enforced: the driver must request an early drop (409, with distance and radius). */
    public static final String EARLY_DROP_CONFIRMATION_REQUIRED = "EARLY_DROP_CONFIRMATION_REQUIRED";
    /** Live trip sharing has no tracking-page address configured ({@code ride.share.baseUrl} empty) (503). */
    public static final String RIDE_SHARE_NOT_CONFIGURED = "RIDE_SHARE_NOT_CONFIGURED";

    /**
     * The ride has no fare: no estimate at booking and Pricing could not quote one at completion, or a payment is
     * recorded for a ride with no fare (409). An administrator completes or corrects it through the admin path.
     */
    public static final String RIDE_FARE_UNAVAILABLE = "RIDE_FARE_UNAVAILABLE";

    private RideErrorCodes() {
    }
}
