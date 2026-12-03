package com.rider.customerservice.client.dto;

/**
 * Mirrors Rider_RideService's own {@code shared.dto.ResponseObject} envelope
 * ({@code {status, object, errorMsg}}) — most of its endpoints (including
 * {@code GET /rides/active}, the one this service calls) wrap their JSON body in this shape.
 * Kept as this service's own local copy per this repo's no-shared-contracts convention (see
 * {@code DmsApiResponse}'s javadoc for the same rationale).
 */
public record RideServiceApiResponse<T>(boolean status, T object, String errorMsg) {
}
