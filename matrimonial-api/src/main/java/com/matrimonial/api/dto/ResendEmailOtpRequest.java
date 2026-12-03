package com.matrimonial.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ResendEmailOtpRequest {

    @NotBlank(message = "{validation.verifyEmailOtpRequest.email.notBlank}")
    @Email(message = "{validation.verifyEmailOtpRequest.email.invalid}")
    private String email;
}
