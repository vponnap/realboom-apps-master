package com.rider.dispatchservice.dispatch.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.rider.dispatchservice.client.dto.RideDetails;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * A driver's open offer as answered by {@code GET /api/v1/dispatch/offers/pending}: the ride's fields (unchanged, at the
 * top level as before) plus the offer window, so the driver app counts down to the server's expiry.
 */
@Getter
@AllArgsConstructor
public class PendingOfferResponse {

    /** The ride, serialized flat (same fields the endpoint always returned). */
    @JsonUnwrapped
    private final RideDetails ride;

    /** The offer's time-to-live in seconds. */
    private final int offerTtlSeconds;

    /** ISO-8601 UTC instant the offer closes. */
    private final String expiresAt;
}
