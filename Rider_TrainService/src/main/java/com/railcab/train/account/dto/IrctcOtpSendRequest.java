package com.railcab.train.account.dto;

import com.railcab.train.account.IrctcAccountConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Asks IRCTC to send its OTP to the owner of an IRCTC login.
 *
 * @param irctcUserLogin the IRCTC login the OTP is for
 */
public record IrctcOtpSendRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = IrctcAccountConstants.LOGIN_PATTERN) String irctcUserLogin) {
}
