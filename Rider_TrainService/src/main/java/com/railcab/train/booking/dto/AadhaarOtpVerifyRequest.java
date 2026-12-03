package com.railcab.train.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request to verify an Aadhaar OTP.
 *
 * @param clientTransactionId the id returned by generate
 * @param otp                 the OTP the user received
 * @param aadhaarConsent      must be {@code true}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AadhaarOtpVerifyRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{5,64}$", message = "invalid clientTransactionId") String clientTransactionId,
        @NotBlank @Size(max = 12) String otp,
        @NotNull(message = "aadhaarConsent is required") @AssertTrue(message = "Aadhaar consent is required") Boolean aadhaarConsent) {
}
