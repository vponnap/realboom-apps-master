package com.railcab.train.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Request to send an Aadhaar OTP. The user's explicit consent must be sent by the client; it is not
 * assumed server-side.
 *
 * @param aadhaarConsent must be {@code true}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AadhaarOtpGenerateRequest(
        @NotNull(message = "aadhaarConsent is required") @AssertTrue(message = "Aadhaar consent is required") Boolean aadhaarConsent) {
}
