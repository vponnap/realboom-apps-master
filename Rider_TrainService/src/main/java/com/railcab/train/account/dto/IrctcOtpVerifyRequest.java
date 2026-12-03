package com.railcab.train.account.dto;

import com.railcab.train.account.IrctcAccountConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The OTP(s) IRCTC sent, posted in the body so they never appear in a URL or access log.
 *
 * @param irctcUserLogin the IRCTC login the OTP is for
 * @param emailCode      the e-mail OTP (required for otp type B or E)
 * @param smsCode        the SMS OTP (required for otp type B or M)
 */
public record IrctcOtpVerifyRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = IrctcAccountConstants.LOGIN_PATTERN) String irctcUserLogin,
        @Size(max = 12) @Pattern(regexp = "^[0-9]*$") String emailCode,
        @Size(max = 12) @Pattern(regexp = "^[0-9]*$") String smsCode) {
}
