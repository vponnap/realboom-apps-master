package com.rider.driverearningsservice.client.dto;

/**
 * Mirrors Rider_DispatchService's own {@code shared.dto.ResponseObject} envelope
 * ({@code {status, object, errorMsg}}).
 */
public record DispatchServiceApiResponse<T>(boolean status, T object, String errorMsg) {
}
