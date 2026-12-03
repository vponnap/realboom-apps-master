package com.matrimonial.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class VerifyEmailOtpRequest {

    @NotBlank(message = "{validation.verifyEmailOtpRequest.email.notBlank}")
    @Email(message = "{validation.verifyEmailOtpRequest.email.invalid}")
    private String email;

    @NotBlank(message = "{validation.verifyEmailOtpRequest.code.notBlank}")
    @Pattern(regexp = "^[0-9]{6}$", message = "{validation.verifyEmailOtpRequest.code.invalid}")
    private String code;
}
