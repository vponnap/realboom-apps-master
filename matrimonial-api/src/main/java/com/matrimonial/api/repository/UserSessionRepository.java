package com.matrimonial.api.repository;

import com.matrimonial.api.domain.UserSession;

import java.util.List;
import java.util.Optional;

public interface UserSessionRepository {
    UserSession save(UserSession userSession);

    Optional<UserSession> findById(String id);

    List<UserSession> findByUserIdOrderByCreatedAtDesc(String userId);

    /** Refresh-token lookup - the hash, never the raw token (see UserSession.refreshTokenHash). */
    Optional<UserSession> findByRefreshTokenHash(String refreshTokenHash);
}
