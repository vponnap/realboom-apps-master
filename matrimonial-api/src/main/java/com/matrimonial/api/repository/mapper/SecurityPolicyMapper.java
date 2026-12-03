package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.SecurityPolicy;
import com.matrimonial.api.repository.document.SecurityPolicyDocument;
import org.springframework.stereotype.Component;

@Component
public class SecurityPolicyMapper {

    public SecurityPolicyDocument toDocument(SecurityPolicy policy) {
        if (policy == null) {
            return null;
        }
        return SecurityPolicyDocument.builder()
                .id(policy.getId())
                .sessionTimeoutMinutes(policy.getSessionTimeoutMinutes())
                .passwordRotationDays(policy.getPasswordRotationDays())
                .forcePasswordChangeOnFirstLogin(policy.isForcePasswordChangeOnFirstLogin())
                .updatedAt(policy.getUpdatedAt())
                .updatedByUserId(policy.getUpdatedByUserId())
                .build();
    }

    public SecurityPolicy toDomain(SecurityPolicyDocument document) {
        if (document == null) {
            return null;
        }
        return SecurityPolicy.builder()
                .id(document.getId())
                .sessionTimeoutMinutes(document.getSessionTimeoutMinutes())
                .passwordRotationDays(document.getPasswordRotationDays())
                .forcePasswordChangeOnFirstLogin(document.isForcePasswordChangeOnFirstLogin())
                .updatedAt(document.getUpdatedAt())
                .updatedByUserId(document.getUpdatedByUserId())
                .build();
    }
}
