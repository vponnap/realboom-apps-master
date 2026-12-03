package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.OpsNotification;
import com.matrimonial.api.repository.OpsNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaOpsNotificationRepositoryImpl implements OpsNotificationRepository {

    private final SpringDataOpsNotificationJpaRepository springDataOpsNotificationJpaRepository;
    private final OpsNotificationEntityMapper opsNotificationEntityMapper;

    @Override
    public OpsNotification save(OpsNotification notification) {
        var saved = springDataOpsNotificationJpaRepository.save(opsNotificationEntityMapper.toEntity(notification));
        return opsNotificationEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<OpsNotification> findById(String id) {
        return springDataOpsNotificationJpaRepository.findById(id).map(opsNotificationEntityMapper::toDomain);
    }

    @Override
    public List<OpsNotification> findAll() {
        return springDataOpsNotificationJpaRepository.findAll().stream()
                .map(opsNotificationEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Page<OpsNotification> findAll(Pageable pageable) {
        return springDataOpsNotificationJpaRepository.findAll(pageable).map(opsNotificationEntityMapper::toDomain);
    }

    @Override
    public List<OpsNotification> findByRead(boolean read) {
        return springDataOpsNotificationJpaRepository.findByRead(read).stream()
                .map(opsNotificationEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Page<OpsNotification> findByRead(boolean read, Pageable pageable) {
        return springDataOpsNotificationJpaRepository.findByRead(read, pageable).map(opsNotificationEntityMapper::toDomain);
    }

    @Override
    public long countByRead(boolean read) {
        return springDataOpsNotificationJpaRepository.countByRead(read);
    }
}
