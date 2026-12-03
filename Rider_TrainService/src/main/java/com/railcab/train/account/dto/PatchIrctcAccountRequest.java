package com.railcab.train.account.dto;

import com.railcab.train.account.IrctcAccountConstants;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Partial update of a linked account. Changing the login needs the same OTP proof as linking.
 *
 * @param irctcUserLogin new IRCTC login, or null to keep the current one
 * @param isPrimary      true to make the account primary; false is refused for the primary account
 */
public record PatchIrctcAccountRequest(
        @Size(max = 100) @Pattern(regexp = IrctcAccountConstants.LOGIN_PATTERN) String irctcUserLogin,
        Boolean isPrimary) {
}
