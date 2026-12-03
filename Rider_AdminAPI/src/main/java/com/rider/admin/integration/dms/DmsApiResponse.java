package com.rider.admin.integration.dms;

/**
 * Mirrors Rider_DMS's {@code com.railcab.dms.common.dto.CommonResponseObject} envelope
 * ({@code {success, message, responseObject, errorCode, timestamp}}) — DMS wraps every
 * JSON response body in this shape, so responses must be deserialized into this wrapper
 * and unwrapped via {@link #responseObject()} instead of binding the target type directly.
 *
 * Kept as this service's own local copy rather than a shared dependency, per this repo's
 * no-shared-contracts convention. Copied verbatim from Rider_DispatchService's
 * {@code com.rider.dispatchservice.client.dto.DmsApiResponse}.
 */
public record DmsApiResponse<T>(
        Boolean success,
        String message,
        T responseObject,
        String errorCode,
        String timestamp
) {
}
