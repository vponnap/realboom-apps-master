package com.rider.rideservice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

/**
 * Body of {@code POST /rides/{rideId}/cancel}.
 *
 * @param reason      why the ride is cancelled; stored as the ride's {@code cancellationReason}. Accepted as
 *                    {@code reason} or {@code cancellationReason} (the name the customer app sends, booking UX 9.8)
 * @param cancelledBy CUSTOMER, DRIVER or SYSTEM; a customer or driver token overrides it
 */
public record CancelRideRequest(@JsonAlias("cancellationReason") String reason, String cancelledBy) {}
