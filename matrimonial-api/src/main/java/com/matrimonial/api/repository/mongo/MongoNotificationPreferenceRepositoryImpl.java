package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.NotificationPreference;
import com.matrimonial.api.repository.NotificationPreferenceRepository;
import com.matrimonial.api.repository.mapper.NotificationPreferenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoNotificationPreferenceRepositoryImpl implements NotificationPreferenceRepository {

    private final SpringDataNotificationPreferenceMongoRepository springDataNotificationPreferenceMongoRepository;
    private final NotificationPreferenceMapper notificationPreferenceMapper;

    @Override
    public NotificationPreference save(NotificationPreference notificationPreference) {
        var saved = springDataNotificationPreferenceMongoRepository.save(notificationPreferenceMapper.toDocument(notificationPreference));
        return notificationPreferenceMapper.toDomain(saved);
    }

    @Override
    public Optional<NotificationPreference> findByUserId(String userId) {
        return springDataNotificationPreferenceMongoRepository.findByUserId(userId)
                .map(notificationPreferenceMapper::toDomain);
    }
}
