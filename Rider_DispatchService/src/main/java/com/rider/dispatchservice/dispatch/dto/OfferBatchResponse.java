package com.rider.dispatchservice.dispatch.dto;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class OfferBatchResponse {
    String rideId;
    List<String> offeredDriverIds;
    int offerTtlSeconds;
    /** ACTIVE, ASSIGNED, EXHAUSTED (no driver found) or CANCELLED; additive field, may be null. */
    String searchStatus;
}
