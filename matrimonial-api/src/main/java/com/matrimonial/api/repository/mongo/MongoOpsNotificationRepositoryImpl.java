package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.OpsNotification;
import com.matrimonial.api.repository.OpsNotificationRepository;
import com.matrimonial.api.repository.mapper.OpsNotificationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoOpsNotificationRepositoryImpl implements OpsNotificationRepository {

    private final SpringDataOpsNotificationMongoRepository springDataOpsNotificationMongoRepository;
    private final OpsNotificationMapper opsNotificationMapper;

    @Override
    public OpsNotification save(OpsNotification notification) {
        var saved = springDataOpsNotificationMongoRepository.save(opsNotificationMapper.toDocument(notification));
        return opsNotificationMapper.toDomain(saved);
    }

    @Override
    public Optional<OpsNotification> findById(String id) {
        return springDataOpsNotificationMongoRepository.findById(id).map(opsNotificationMapper::toDomain);
    }

    @Override
    public List<OpsNotification> findAll() {
        return springDataOpsNotificationMongoRepository.findAll().stream()
                .map(opsNotificationMapper::toDomain)
                .toList();
    }

    @Override
    public Page<OpsNotification> findAll(Pageable pageable) {
        return springDataOpsNotificationMongoRepository.findAll(pageable).map(opsNotificationMapper::toDomain);
    }

    @Override
    public List<OpsNotification> findByRead(boolean read) {
        return springDataOpsNotificationMongoRepository.findByRead(read).stream()
                .map(opsNotificationMapper::toDomain)
                .toList();
    }

    @Override
    public Page<OpsNotification> findByRead(boolean read, Pageable pageable) {
        return springDataOpsNotificationMongoRepository.findByRead(read, pageable).map(opsNotificationMapper::toDomain);
    }

    @Override
    public long countByRead(boolean read) {
        return springDataOpsNotificationMongoRepository.countByRead(read);
    }
}
