package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.UserSession;
import org.springframework.stereotype.Component;

@Component
class UserSessionEntityMapper {

    UserSessionEntity toEntity(UserSession userSession) {
        if (userSession == null) {
            return null;
        }
        return UserSessionEntity.builder()
                .id(userSession.getId())
                .userId(userSession.getUserId())
                .device(userSession.getDevice())
                .browser(userSession.getBrowser())
                .ipAddress(userSession.getIpAddress())
                .createdAt(userSession.getCreatedAt())
                .lastActiveAt(userSession.getLastActiveAt())
                .revoked(userSession.isRevoked())
                .refreshTokenHash(userSession.getRefreshTokenHash())
                .refreshExpiresAt(userSession.getRefreshExpiresAt())
                .build();
    }

    UserSession toDomain(UserSessionEntity entity) {
        if (entity == null) {
            return null;
        }
        return UserSession.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .device(entity.getDevice())
                .browser(entity.getBrowser())
                .ipAddress(entity.getIpAddress())
                .createdAt(entity.getCreatedAt())
                .lastActiveAt(entity.getLastActiveAt())
                .revoked(entity.isRevoked())
                .refreshTokenHash(entity.getRefreshTokenHash())
                .refreshExpiresAt(entity.getRefreshExpiresAt())
                .build();
    }
}
