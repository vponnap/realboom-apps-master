package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class SecurityPolicyResponse {
    private int sessionTimeoutMinutes;
    private int passwordRotationDays;
    private boolean forcePasswordChangeOnFirstLogin;
    private Instant updatedAt;
    private String updatedByUserId;
}
