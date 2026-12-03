package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataPhoneOtpJpaRepository extends JpaRepository<PhoneOtpEntity, String> {
    Optional<PhoneOtpEntity> findByUserId(String userId);
}
