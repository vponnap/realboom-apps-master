package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.User;
import org.springframework.stereotype.Component;

@Component
class UserEntityMapper {

    UserEntity toEntity(User user) {
        if (user == null) {
            return null;
        }
        return UserEntity.builder()
                .id(user.getId())
                .email(user.getEmail())
                .passwordHash(user.getPasswordHash())
                .verified(user.isVerified())
                .googleId(user.getGoogleId())
                .roles(user.getRoles())
                .accountStatus(user.getAccountStatus())
                .tokensValidAfter(user.getTokensValidAfter())
                .passwordChangedAt(user.getPasswordChangedAt())
                .forcePasswordChange(user.isForcePasswordChange())
                .lastLoginAt(user.getLastLoginAt())
                .lastFailedLoginAt(user.getLastFailedLoginAt())
                .failedLoginAttempts(user.getFailedLoginAttempts())
                .phoneNumber(user.getPhoneNumber())
                .phoneVerified(user.isPhoneVerified())
                .avatarFileId(user.getAvatarFileId())
                .tenantId(user.getTenantId())
                .franchiseId(user.getFranchiseId())
                .registrationSource(user.getRegistrationSource())
                .preferredLanguage(user.getPreferredLanguage())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }

    User toDomain(UserEntity entity) {
        if (entity == null) {
            return null;
        }
        return User.builder()
                .id(entity.getId())
                .email(entity.getEmail())
                .passwordHash(entity.getPasswordHash())
                .verified(entity.isVerified())
                .googleId(entity.getGoogleId())
                .roles(entity.getRoles())
                .accountStatus(entity.getAccountStatus())
                .tokensValidAfter(entity.getTokensValidAfter())
                .passwordChangedAt(entity.getPasswordChangedAt())
                .forcePasswordChange(entity.isForcePasswordChange())
                .lastLoginAt(entity.getLastLoginAt())
                .lastFailedLoginAt(entity.getLastFailedLoginAt())
                .failedLoginAttempts(entity.getFailedLoginAttempts())
                .phoneNumber(entity.getPhoneNumber())
                .phoneVerified(entity.isPhoneVerified())
                .avatarFileId(entity.getAvatarFileId())
                .tenantId(entity.getTenantId())
                .franchiseId(entity.getFranchiseId())
                .registrationSource(entity.getRegistrationSource() == null
                        ? com.matrimonial.api.domain.DomainEnums.RegistrationSource.SELF : entity.getRegistrationSource())
                .preferredLanguage(entity.getPreferredLanguage())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
