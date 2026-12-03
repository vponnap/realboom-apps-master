package com.rider.rideservice.client.dto;

/**
 * Pricing, Dispatch, and Location all wrap every response body in this
 * {@code {status, object, errorMsg}} envelope (the same {@code shared.dto.ResponseObject}
 * pattern copied from the monolith into each extracted service). This service's own
 * {@code RideController} does NOT use this envelope (its endpoints return raw DTOs), so
 * only outbound clients calling those three services need to unwrap it.
 */
public record ResponseEnvelope<T>(boolean status, T object, String errorMsg) {}
