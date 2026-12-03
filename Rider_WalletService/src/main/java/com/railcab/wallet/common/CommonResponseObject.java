package com.railcab.wallet.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * Response envelope of every endpoint (docs/WALLET_API_CONTRACT.md): {@code success, message, responseObject,
 * errorCode, timestamp}. {@code errorCode} and {@code timestamp} are only set on failures.
 *
 * @param success        whether the request succeeded
 * @param message        human-readable outcome
 * @param responseObject payload on success, field errors on a validation failure
 * @param errorCode      contract error code on failure
 * @param timestamp      time of the failure
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Generic response envelope returned by every endpoint in this service.")
public record CommonResponseObject(
        @Schema(description = "Whether the request succeeded.", example = "true") Boolean success,
        @Schema(description = "Human-readable summary of the outcome.", example = "Success") String message,
        @Schema(description = "Endpoint payload on success, or field errors on validation failure.") Object responseObject,
        @Schema(description = "Contract error code, e.g. INSUFFICIENT_BALANCE. Null on success.") String errorCode,
        @Schema(description = "Time of the failure. Null on success.") Instant timestamp) {

    private static final String SUCCESS = "Success";

    /** @return a success envelope */
    public static CommonResponseObject success(Object responseObject) {
        return new CommonResponseObject(true, SUCCESS, responseObject, null, null);
    }

    /** @return a failure envelope */
    public static CommonResponseObject failure(String message, String errorCode, Instant at) {
        return new CommonResponseObject(false, message, null, errorCode, at);
    }

    /** @return a validation failure envelope carrying the field errors */
    public static CommonResponseObject validationFailure(String message, Object fieldErrors, String errorCode,
                                                         Instant at) {
        return new CommonResponseObject(false, message, fieldErrors, errorCode, at);
    }
}
