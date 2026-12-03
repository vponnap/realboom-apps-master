package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class VerifyPhoneOtpRequest {

    @NotBlank(message = "{validation.verifyPhoneOtpRequest.code.notBlank}")
    @Pattern(regexp = "^[0-9]{6}$", message = "{validation.verifyPhoneOtpRequest.code.invalid}")
    private String code;
}
