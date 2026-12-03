package com.matrimonial.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "{validation.loginRequest.email.notBlank}")
    @Email(message = "{validation.loginRequest.email.invalid}")
    private String email;

    @NotBlank(message = "{validation.loginRequest.password.notBlank}")
    private String password;
}
