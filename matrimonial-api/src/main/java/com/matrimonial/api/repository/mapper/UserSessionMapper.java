package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.UserSession;
import com.matrimonial.api.repository.document.UserSessionDocument;
import org.springframework.stereotype.Component;

@Component
public class UserSessionMapper {

    public UserSessionDocument toDocument(UserSession userSession) {
        if (userSession == null) {
            return null;
        }
        return UserSessionDocument.builder()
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

    public UserSession toDomain(UserSessionDocument document) {
        if (document == null) {
            return null;
        }
        return UserSession.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .device(document.getDevice())
                .browser(document.getBrowser())
                .ipAddress(document.getIpAddress())
                .createdAt(document.getCreatedAt())
                .lastActiveAt(document.getLastActiveAt())
                .revoked(document.isRevoked())
                .refreshTokenHash(document.getRefreshTokenHash())
                .refreshExpiresAt(document.getRefreshExpiresAt())
                .build();
    }
}
