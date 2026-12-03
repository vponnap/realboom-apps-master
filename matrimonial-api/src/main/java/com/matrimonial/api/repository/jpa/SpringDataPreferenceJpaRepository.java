package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataPreferenceJpaRepository extends JpaRepository<PreferenceEntity, String> {
    Optional<PreferenceEntity> findByProfileId(String profileId);
}
