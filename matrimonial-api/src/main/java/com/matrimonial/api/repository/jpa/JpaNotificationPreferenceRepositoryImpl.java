package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.NotificationPreference;
import com.matrimonial.api.repository.NotificationPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaNotificationPreferenceRepositoryImpl implements NotificationPreferenceRepository {

    private final SpringDataNotificationPreferenceJpaRepository springDataNotificationPreferenceJpaRepository;
    private final NotificationPreferenceEntityMapper notificationPreferenceEntityMapper;

    @Override
    public NotificationPreference save(NotificationPreference notificationPreference) {
        var saved = springDataNotificationPreferenceJpaRepository.save(notificationPreferenceEntityMapper.toEntity(notificationPreference));
        return notificationPreferenceEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<NotificationPreference> findByUserId(String userId) {
        return springDataNotificationPreferenceJpaRepository.findByUserId(userId)
                .map(notificationPreferenceEntityMapper::toDomain);
    }
}
