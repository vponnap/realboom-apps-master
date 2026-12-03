package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Body of both `POST /api/v1/matrimony/auth/refresh` and `POST /api/v1/matrimony/auth/logout`. */
@Data
public class RefreshTokenRequest {

    @NotBlank(message = "refreshToken is required")
    private String refreshToken;
}
