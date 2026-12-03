package com.railcab.ims.scanning.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.scanning.ScanEvent;
import com.railcab.ims.scanning.ScanEventRepository;
import com.railcab.ims.scanning.persistence.mongo.ScanEventDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ScanEventMongoRepositoryAdapter implements ScanEventRepository {

    private final ScanEventMongoSpringRepository springRepository;

    ScanEventMongoRepositoryAdapter(ScanEventMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ScanEvent save(ScanEvent event) {
        return toDomain(springRepository.save(toDocument(event)));
    }

    @Override
    public Optional<ScanEvent> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ScanEvent toDomain(ScanEventDocument doc) {
        return ScanEvent.builder()
                .id(doc.getId())
                .deviceId(doc.getDeviceId())
                .rawData(doc.getRawData())
                .clientCapturedAt(doc.getClientCapturedAt())
                .receivedAt(doc.getReceivedAt())
                .build();
    }

    private ScanEventDocument toDocument(ScanEvent event) {
        return ScanEventDocument.builder()
                .id(event.getId())
                .deviceId(event.getDeviceId())
                .rawData(event.getRawData())
                .clientCapturedAt(event.getClientCapturedAt())
                .receivedAt(event.getReceivedAt())
                .build();
    }
}
