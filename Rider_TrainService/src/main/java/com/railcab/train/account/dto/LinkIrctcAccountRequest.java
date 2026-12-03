package com.railcab.train.account.dto;

import com.railcab.train.account.IrctcAccountConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request to link an IRCTC login to the caller. The login must have been verified with IRCTC's OTP
 * (otp/send + otp/verify) in the last 15 minutes.
 *
 * @param irctcUserLogin the IRCTC login id
 * @param isPrimary      make it the primary account (it is forced to primary when it is the first)
 */
public record LinkIrctcAccountRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = IrctcAccountConstants.LOGIN_PATTERN) String irctcUserLogin,
        Boolean isPrimary) {
}
