package com.matrimonial.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SecurityPolicyRequest {

    @NotNull(message = "sessionTimeoutMinutes is required")
    @Min(value = 5, message = "sessionTimeoutMinutes must be between 5 and 120")
    @Max(value = 120, message = "sessionTimeoutMinutes must be between 5 and 120")
    private Integer sessionTimeoutMinutes;

    @NotNull(message = "passwordRotationDays is required")
    @Min(value = 30, message = "passwordRotationDays must be between 30 and 365")
    @Max(value = 365, message = "passwordRotationDays must be between 30 and 365")
    private Integer passwordRotationDays;

    private boolean forcePasswordChangeOnFirstLogin;
}
