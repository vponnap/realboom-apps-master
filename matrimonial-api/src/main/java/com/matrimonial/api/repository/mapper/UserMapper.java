package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.document.UserDocument;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserDocument toDocument(User user) {
        if (user == null) {
            return null;
        }
        return UserDocument.builder()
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

    public User toDomain(UserDocument document) {
        if (document == null) {
            return null;
        }
        return User.builder()
                .id(document.getId())
                .email(document.getEmail())
                .passwordHash(document.getPasswordHash())
                .verified(document.isVerified())
                .googleId(document.getGoogleId())
                .roles(document.getRoles())
                .accountStatus(document.getAccountStatus())
                .tokensValidAfter(document.getTokensValidAfter())
                .passwordChangedAt(document.getPasswordChangedAt())
                .forcePasswordChange(document.isForcePasswordChange())
                .lastLoginAt(document.getLastLoginAt())
                .lastFailedLoginAt(document.getLastFailedLoginAt())
                .failedLoginAttempts(document.getFailedLoginAttempts())
                .phoneNumber(document.getPhoneNumber())
                .phoneVerified(document.isPhoneVerified())
                .avatarFileId(document.getAvatarFileId())
                .tenantId(document.getTenantId())
                .franchiseId(document.getFranchiseId())
                .registrationSource(document.getRegistrationSource() == null
                        ? com.matrimonial.api.domain.DomainEnums.RegistrationSource.SELF : document.getRegistrationSource())
                .preferredLanguage(document.getPreferredLanguage())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
