package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.EmailVerificationToken;
import org.springframework.stereotype.Component;

@Component
class EmailVerificationTokenEntityMapper {

    EmailVerificationTokenEntity toEntity(EmailVerificationToken token) {
        if (token == null) {
            return null;
        }
        return EmailVerificationTokenEntity.builder()
                .id(token.getId())
                .userId(token.getUserId())
                .token(token.getToken())
                .expiresAt(token.getExpiresAt())
                .used(token.isUsed())
                .createdAt(token.getCreatedAt())
                .build();
    }

    EmailVerificationToken toDomain(EmailVerificationTokenEntity entity) {
        if (entity == null) {
            return null;
        }
        return EmailVerificationToken.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .token(entity.getToken())
                .expiresAt(entity.getExpiresAt())
                .used(entity.isUsed())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
