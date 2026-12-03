package com.rider.rideservice.share.dto;

import java.time.Instant;

/**
 * Answer of {@code POST /rides/{rideId}/share-links}.
 *
 * @param url       {@code {ride.share.baseUrl}/track#{token}}; the token is only ever shown here
 * @param expiresAt when the link stops working at the latest (it also stops shortly after the ride ends)
 */
public record ShareLinkResponse(String url, Instant expiresAt) {
}
