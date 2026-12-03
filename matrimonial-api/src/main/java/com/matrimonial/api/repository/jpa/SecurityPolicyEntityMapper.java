package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SecurityPolicy;
import org.springframework.stereotype.Component;

@Component
class SecurityPolicyEntityMapper {

    SecurityPolicyEntity toEntity(SecurityPolicy policy) {
        if (policy == null) {
            return null;
        }
        return SecurityPolicyEntity.builder()
                .id(policy.getId())
                .sessionTimeoutMinutes(policy.getSessionTimeoutMinutes())
                .passwordRotationDays(policy.getPasswordRotationDays())
                .forcePasswordChangeOnFirstLogin(policy.isForcePasswordChangeOnFirstLogin())
                .updatedAt(policy.getUpdatedAt())
                .updatedByUserId(policy.getUpdatedByUserId())
                .build();
    }

    SecurityPolicy toDomain(SecurityPolicyEntity entity) {
        if (entity == null) {
            return null;
        }
        return SecurityPolicy.builder()
                .id(entity.getId())
                .sessionTimeoutMinutes(entity.getSessionTimeoutMinutes())
                .passwordRotationDays(entity.getPasswordRotationDays())
                .forcePasswordChangeOnFirstLogin(entity.isForcePasswordChangeOnFirstLogin())
                .updatedAt(entity.getUpdatedAt())
                .updatedByUserId(entity.getUpdatedByUserId())
                .build();
    }
}
