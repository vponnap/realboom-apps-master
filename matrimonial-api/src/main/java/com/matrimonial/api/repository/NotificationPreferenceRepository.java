package com.matrimonial.api.repository;

import com.matrimonial.api.domain.NotificationPreference;

import java.util.Optional;

public interface NotificationPreferenceRepository {
    NotificationPreference save(NotificationPreference notificationPreference);

    Optional<NotificationPreference> findByUserId(String userId);
}
