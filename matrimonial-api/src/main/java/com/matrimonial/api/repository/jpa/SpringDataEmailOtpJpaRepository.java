package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataEmailOtpJpaRepository extends JpaRepository<EmailOtpEntity, String> {
    Optional<EmailOtpEntity> findByUserId(String userId);
}
