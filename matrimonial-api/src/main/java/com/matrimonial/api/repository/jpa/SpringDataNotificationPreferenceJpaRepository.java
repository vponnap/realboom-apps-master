package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataNotificationPreferenceJpaRepository extends JpaRepository<NotificationPreferenceEntity, String> {
    Optional<NotificationPreferenceEntity> findByUserId(String userId);
}
