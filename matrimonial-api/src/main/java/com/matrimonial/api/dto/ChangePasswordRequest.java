package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChangePasswordRequest {

    @NotBlank(message = "{validation.changePasswordRequest.currentPassword.notBlank}")
    private String currentPassword;

    @NotBlank(message = "{validation.changePasswordRequest.newPassword.notBlank}")
    @Size(min = 8, message = "{validation.changePasswordRequest.newPassword.size}")
    private String newPassword;
}
