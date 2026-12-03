package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The {@code {success, message, responseObject}} envelope of Rider_UAM and Rider_FranchiseService (their
 * {@code CommonResponseObject}), unlike the {@link ResponseEnvelope} of Pricing, Dispatch and Location.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CommonEnvelope<T>(Boolean success, String message, T responseObject) {
}
