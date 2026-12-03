package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataPrivacySettingJpaRepository extends JpaRepository<PrivacySettingEntity, String> {
    Optional<PrivacySettingEntity> findByProfileId(String profileId);
}
