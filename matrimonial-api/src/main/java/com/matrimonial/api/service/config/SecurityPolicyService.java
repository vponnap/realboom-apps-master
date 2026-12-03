package com.matrimonial.api.service.config;

import com.matrimonial.api.domain.SecurityPolicy;
import com.matrimonial.api.dto.SecurityPolicyRequest;
import com.matrimonial.api.dto.SecurityPolicyResponse;
import com.matrimonial.api.repository.SecurityPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * A single app-wide row (no per-user policies) - any OPS account can view/change it,
 * matching this app's current single-tier OPS role (no ADMIN tier yet, see CLAUDE.md).
 * sessionTimeoutMinutes is enforced for real in JwtAuthenticationFilter (an idle
 * UserSession past this many minutes is rejected); passwordRotationDays only sets
 * AccountSelfResponse.passwordRotationDue - a soft nudge, never a login-blocking gate.
 */
@Service
@RequiredArgsConstructor
public class SecurityPolicyService {

    public static final String SINGLETON_ID = SettingsConstants.SINGLETON_ID;

    private final SecurityPolicyRepository securityPolicyRepository;

    public SecurityPolicyResponse getPolicy() {
        return toResponse(getOrCreateDefault());
    }

    public SecurityPolicyResponse updatePolicy(SecurityPolicyRequest request, String updatedByUserId) {
        SecurityPolicy policy = getOrCreateDefault();
        policy.setSessionTimeoutMinutes(request.getSessionTimeoutMinutes());
        policy.setPasswordRotationDays(request.getPasswordRotationDays());
        policy.setForcePasswordChangeOnFirstLogin(request.isForcePasswordChangeOnFirstLogin());
        policy.setUpdatedAt(Instant.now());
        policy.setUpdatedByUserId(updatedByUserId);
        return toResponse(securityPolicyRepository.save(policy));
    }

    /** Used by JwtAuthenticationFilter and AccountService - never creates a row itself, just defaults. */
    public int currentSessionTimeoutMinutes() {
        return securityPolicyRepository.findById(SINGLETON_ID)
                .map(SecurityPolicy::getSessionTimeoutMinutes)
                .orElse(SettingsConstants.DEFAULT_SESSION_TIMEOUT_MINUTES);
    }

    public int currentPasswordRotationDays() {
        return securityPolicyRepository.findById(SINGLETON_ID)
                .map(SecurityPolicy::getPasswordRotationDays)
                .orElse(SettingsConstants.DEFAULT_PASSWORD_ROTATION_DAYS);
    }

    /** Used by AuthService to decide whether a user's first-ever login should force a password change. */
    public boolean isForcePasswordChangeOnFirstLoginEnabled() {
        return securityPolicyRepository.findById(SINGLETON_ID)
                .map(SecurityPolicy::isForcePasswordChangeOnFirstLogin)
                .orElse(false);
    }

    private SecurityPolicy getOrCreateDefault() {
        return securityPolicyRepository.findById(SINGLETON_ID).orElseGet(() -> SecurityPolicy.builder()
                .id(SINGLETON_ID)
                .sessionTimeoutMinutes(SettingsConstants.DEFAULT_SESSION_TIMEOUT_MINUTES)
                .passwordRotationDays(SettingsConstants.DEFAULT_PASSWORD_ROTATION_DAYS)
                .updatedAt(Instant.now())
                .build());
    }

    private SecurityPolicyResponse toResponse(SecurityPolicy policy) {
        return SecurityPolicyResponse.builder()
                .sessionTimeoutMinutes(policy.getSessionTimeoutMinutes())
                .passwordRotationDays(policy.getPasswordRotationDays())
                .forcePasswordChangeOnFirstLogin(policy.isForcePasswordChangeOnFirstLogin())
                .updatedAt(policy.getUpdatedAt())
                .updatedByUserId(policy.getUpdatedByUserId())
                .build();
    }
}
