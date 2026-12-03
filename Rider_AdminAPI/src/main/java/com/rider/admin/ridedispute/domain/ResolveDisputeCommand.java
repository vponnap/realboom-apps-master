package com.rider.admin.ridedispute.domain;

import java.math.BigDecimal;

/**
 * A validated request to settle one disputed ride. {@code finalFare} is set only for {@link DisputeResolution#ADJUST};
 * {@code actorUserId} is the signed-in admin taken from the access token, never from the request body.
 */
public record ResolveDisputeCommand(String rideId, DisputeResolution resolution, BigDecimal finalFare, String finalFareCurrency, String note,
                                    String actorUserId) {
}
