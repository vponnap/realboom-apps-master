package com.railcab.ims.traceability.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.traceability.SerialUnit;
import com.railcab.ims.traceability.SerialUnitRepository;
import com.railcab.ims.traceability.persistence.mongo.SerialUnitDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class SerialUnitMongoRepositoryAdapter implements SerialUnitRepository {

    private final SerialUnitMongoSpringRepository springRepository;

    SerialUnitMongoRepositoryAdapter(SerialUnitMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public SerialUnit save(SerialUnit serialUnit) {
        return toDomain(springRepository.save(toDocument(serialUnit)));
    }

    @Override
    public Optional<SerialUnit> findBySerialNumber(String serialNumber) {
        return springRepository.findById(serialNumber).map(this::toDomain);
    }

    @Override
    public boolean existsBySerialNumber(String serialNumber) {
        return springRepository.existsById(serialNumber);
    }

    private SerialUnit toDomain(SerialUnitDocument doc) {
        return SerialUnit.builder()
                .serialNumber(doc.getSerialNumber())
                .itemId(doc.getItemId())
                .lotId(doc.getLotId())
                .state(doc.getState())
                .currentBucketKey(doc.getCurrentBucketKey())
                .warrantyStart(doc.getWarrantyStart())
                .customerRef(doc.getCustomerRef())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private SerialUnitDocument toDocument(SerialUnit serialUnit) {
        return SerialUnitDocument.builder()
                .serialNumber(serialUnit.getSerialNumber())
                .itemId(serialUnit.getItemId())
                .lotId(serialUnit.getLotId())
                .state(serialUnit.getState())
                .currentBucketKey(serialUnit.getCurrentBucketKey())
                .warrantyStart(serialUnit.getWarrantyStart())
                .customerRef(serialUnit.getCustomerRef())
                .version(serialUnit.getVersion())
                .audit(toAuditInfoDocument(serialUnit.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoDocument audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfo.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }

    private AuditInfoDocument toAuditInfoDocument(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoDocument.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
