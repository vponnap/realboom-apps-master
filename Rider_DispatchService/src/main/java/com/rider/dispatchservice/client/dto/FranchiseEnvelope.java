package com.rider.dispatchservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Rider_FranchiseService's {@code {success, message, responseObject, errorCode}} envelope. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FranchiseEnvelope<T>(Boolean success, T responseObject, String errorCode) {
}
