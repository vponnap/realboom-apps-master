package com.railcab.ims.traceability.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.traceability.SerialUnit;
import com.railcab.ims.traceability.SerialUnitRepository;
import com.railcab.ims.traceability.persistence.jpa.SerialUnitEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class SerialUnitJpaRepositoryAdapter implements SerialUnitRepository {

    private final SerialUnitJpaSpringRepository springRepository;

    SerialUnitJpaRepositoryAdapter(SerialUnitJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public SerialUnit save(SerialUnit serialUnit) {
        return toDomain(springRepository.save(toEntity(serialUnit)));
    }

    @Override
    public Optional<SerialUnit> findBySerialNumber(String serialNumber) {
        return springRepository.findById(serialNumber).map(this::toDomain);
    }

    @Override
    public boolean existsBySerialNumber(String serialNumber) {
        return springRepository.existsById(serialNumber);
    }

    private SerialUnit toDomain(SerialUnitEntity entity) {
        return SerialUnit.builder()
                .serialNumber(entity.getSerialNumber())
                .itemId(entity.getItemId())
                .lotId(entity.getLotId())
                .state(entity.getState())
                .currentBucketKey(entity.getCurrentBucketKey())
                .warrantyStart(entity.getWarrantyStart())
                .customerRef(entity.getCustomerRef())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private SerialUnitEntity toEntity(SerialUnit serialUnit) {
        return SerialUnitEntity.builder()
                .serialNumber(serialUnit.getSerialNumber())
                .itemId(serialUnit.getItemId())
                .lotId(serialUnit.getLotId())
                .state(serialUnit.getState())
                .currentBucketKey(serialUnit.getCurrentBucketKey())
                .warrantyStart(serialUnit.getWarrantyStart())
                .customerRef(serialUnit.getCustomerRef())
                .version(serialUnit.getVersion())
                .audit(toAuditInfoEmbeddable(serialUnit.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoEmbeddable audit) {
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

    private AuditInfoEmbeddable toAuditInfoEmbeddable(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoEmbeddable.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
