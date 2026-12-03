package com.matrimonial.api.domain;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A single, app-wide row (id is always SecurityPolicyService.SINGLETON_ID) - not
 * per-user. Session-timeout is enforced for real in JwtAuthenticationFilter (an idle
 * UserSession, per its lastActiveAt, is rejected past this many minutes); password
 * rotation is a soft nudge only (AccountSelfResponse.passwordRotationDue), no hard
 * block - it is a nudge, not a login-blocking gate.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityPolicy {
    private String id;

    @Min(5)
    @Max(120)
    private int sessionTimeoutMinutes;

    @Min(30)
    @Max(365)
    private int passwordRotationDays;

    /** When true, a user with no prior lastLoginAt gets forcePasswordChange set on this login. */
    private boolean forcePasswordChangeOnFirstLogin;

    @NotNull
    private Instant updatedAt;

    private String updatedByUserId;
}
