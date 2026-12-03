package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataEmailVerificationTokenJpaRepository extends JpaRepository<EmailVerificationTokenEntity, String> {
    Optional<EmailVerificationTokenEntity> findByToken(String token);
}
