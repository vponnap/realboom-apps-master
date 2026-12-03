package com.railcab.uam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Local username/password login credentials, resolved internally from UnifiedLoginRequest.")
public record LoginRequest(
        @Schema(description = "Account username.", example = "jane.doe") @NotBlank String username,
        @Schema(description = "Account password.") @NotBlank String password,
        // Optional — only required on the resubmit after the server returns MfaChallengeRequiredResponse.
        @Schema(description = "TOTP code, required only on the resubmit after an MfaChallengeRequiredResponse.") String totpCode
) {
}
