package com.railcab.uam.securitypolicy;

import com.railcab.uam.helper.AccountPolicy;
import com.railcab.uam.helper.ApiSecurityPolicy;
import com.railcab.uam.helper.LoginPolicy;
import com.railcab.uam.helper.MfaPolicy;
import com.railcab.uam.helper.PasswordPolicy;
import com.railcab.uam.helper.SessionPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Create/update payload for a security policy, optionally scoped to a tenant and/or application.")
public record UpsertSecurityPolicyRequest(
        @Schema(description = "Tenant this policy applies to. Null means it applies globally.") String tenantId,
        @Schema(description = "Application this policy applies to. Null means it applies to all applications for the tenant.") String applicationId,
        @Schema(description = "Policy name.", example = "Default Security Policy") @NotBlank String name,
        @Schema(description = "Free-text description.") String description,
        @Schema(description = "Password strength/rotation rules.") PasswordPolicy passwordPolicy,
        @Schema(description = "Login/lockout rules.") LoginPolicy loginPolicy,
        @Schema(description = "Session timeout/concurrency rules.") SessionPolicy sessionPolicy,
        @Schema(description = "MFA enforcement rules.") MfaPolicy mfaPolicy,
        @Schema(description = "API/client security rules.") ApiSecurityPolicy apiSecurityPolicy,
        @Schema(description = "Account lockout/activation rules.") AccountPolicy accountPolicy
) {
}
