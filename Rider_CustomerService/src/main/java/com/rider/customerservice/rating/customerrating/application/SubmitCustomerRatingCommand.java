package com.rider.customerservice.rating.customerrating.application;

/**
 * A driver rating the customer of one ride. Identity comes from the verified token, never from the body.
 *
 * @param callerId         the caller's user id (token subject)
 * @param callerIsDriver   whether the caller's token is a DRIVER token
 * @param tenantId         the caller's session organization, null when it has none
 * @param callerCredential the caller's credential, forwarded to Rider_RideService for the ride read
 */
public record SubmitCustomerRatingCommand(
        String rideId,
        String callerId,
        boolean callerIsDriver,
        String tenantId,
        String callerCredential,
        int rating,
        String comment
) {
}
