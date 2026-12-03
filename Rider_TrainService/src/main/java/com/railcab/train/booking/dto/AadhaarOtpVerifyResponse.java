package com.railcab.train.booking.dto;

/**
 * Result of OTP verification.
 *
 * @param Message             IRCTC status passed through (capitalised name kept for the apps)
 * @param clientTransactionId the id that was verified
 */
public record AadhaarOtpVerifyResponse(Object Message, String clientTransactionId) {
}
