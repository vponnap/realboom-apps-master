package com.railcab.train.booking.dto;

/**
 * Result of OTP generation; the status fields are IRCTC values passed through as plain JSON types.
 *
 * @param clientTransactionId id to send back with the OTP
 * @param status              IRCTC status
 * @param resendOTPTime       seconds until a resend is allowed
 * @param resend_OTP_Left     resends left
 */
public record AadhaarOtpGenerateResponse(String clientTransactionId, Object status, Object resendOTPTime, Object resend_OTP_Left) {
}
