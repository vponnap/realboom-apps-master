package com.railcab.train.account.dto;

import jakarta.validation.constraints.Size;

/**
 * Details sent to IRCTC's forgot password / forgot user id service.
 *
 * @param userLoginId IRCTC login (for password recovery)
 * @param email       registered e-mail
 * @param mobile      registered mobile
 * @param otpType     IRCTC otp type
 * @param dob         date of birth as IRCTC expects it
 */
public record IrctcForgotRequest(
        @Size(max = 100) String userLoginId,
        @Size(max = 200) String email,
        @Size(max = 20) String mobile,
        @Size(max = 5) String otpType,
        @Size(max = 20) String dob) {
}
