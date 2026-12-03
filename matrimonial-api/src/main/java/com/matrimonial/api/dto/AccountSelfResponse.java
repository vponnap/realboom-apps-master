package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * "Who am I" for the account/profile screen - email, roles, and account/security fields.
 * No separate ops-only response shape needed: an OPS account is just a User whose roles
 * happen to include OPS, and every field here already applies uniformly to both.
 */
@Data
@Builder
public class AccountSelfResponse {
    private String userId;
    private String email;
    private List<DomainEnums.Role> roles;
    private DomainEnums.AccountStatus accountStatus;
    private boolean emailVerified;
    private String phoneNumber;
    private boolean phoneVerified;

    /**
     * Null when the account has no avatar - the UI falls back to initials. The value changes on
     * every upload, so a client keying its image cache on it never shows the replaced picture.
     */
    private String avatarFileId;
    private boolean photoVerified;
    private DomainEnums.ProfileVerificationLevel verificationLevel;
    private Instant passwordChangedAt;
    private Instant lastLoginAt;
    private Instant lastFailedLoginAt;
    private int failedLoginAttempts;
    private Instant createdAt;

    /** True once passwordChangedAt (or createdAt if never changed) is older than the current SecurityPolicy.passwordRotationDays - a nudge, never enforced at login. */
    private boolean passwordRotationDue;
}
