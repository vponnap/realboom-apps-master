package com.rider.customerservice.client.dto;

/**
 * Mirrors Rider_WalletService's response envelope ({@code success, message, responseObject, errorCode}); this service
 * keeps its own copy of the shape, as with the other sibling-service envelopes.
 */
public record WalletApiResponse<T>(Boolean success, String message, T responseObject, String errorCode) {
}
