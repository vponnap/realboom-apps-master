package com.railcab.ims.scanning.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.scanning.ScanEvent;
import com.railcab.ims.scanning.ScanEventRepository;
import com.railcab.ims.scanning.persistence.jpa.ScanEventEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ScanEventJpaRepositoryAdapter implements ScanEventRepository {

    private final ScanEventJpaSpringRepository springRepository;

    ScanEventJpaRepositoryAdapter(ScanEventJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ScanEvent save(ScanEvent event) {
        return toDomain(springRepository.save(toEntity(event)));
    }

    @Override
    public Optional<ScanEvent> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ScanEvent toDomain(ScanEventEntity entity) {
        return ScanEvent.builder()
                .id(entity.getId())
                .deviceId(entity.getDeviceId())
                .rawData(entity.getRawData())
                .clientCapturedAt(entity.getClientCapturedAt())
                .receivedAt(entity.getReceivedAt())
                .build();
    }

    private ScanEventEntity toEntity(ScanEvent event) {
        return ScanEventEntity.builder()
                .id(event.getId())
                .deviceId(event.getDeviceId())
                .rawData(event.getRawData())
                .clientCapturedAt(event.getClientCapturedAt())
                .receivedAt(event.getReceivedAt())
                .build();
    }
}
