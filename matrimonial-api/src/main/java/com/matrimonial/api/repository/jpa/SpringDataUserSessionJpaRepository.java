package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataUserSessionJpaRepository extends JpaRepository<UserSessionEntity, String> {
    List<UserSessionEntity> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<UserSessionEntity> findByRefreshTokenHash(String refreshTokenHash);
}
