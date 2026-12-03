package com.railcab.ims.counting.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.counting.CountDocument;
import com.railcab.ims.counting.CountRepository;
import com.railcab.ims.counting.persistence.jpa.CountEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class CountJpaRepositoryAdapter implements CountRepository {

    private final CountJpaSpringRepository springRepository;

    CountJpaRepositoryAdapter(CountJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CountDocument save(CountDocument count) {
        return toDomain(springRepository.save(toEntity(count)));
    }

    @Override
    public Optional<CountDocument> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private CountDocument toDomain(CountEntity entity) {
        return CountDocument.builder()
                .id(entity.getId())
                .legalEntityId(entity.getLegalEntityId())
                .siteId(entity.getSiteId())
                .locationId(entity.getLocationId())
                .itemId(entity.getItemId())
                .state(entity.getState())
                .assignedTo(entity.getAssignedTo())
                .countedBy(entity.getCountedBy())
                .countedQuantity(entity.getCountedQuantity())
                .expectedQuantityAtSubmit(entity.getExpectedQuantityAtSubmit())
                .variance(entity.getVariance())
                .rootCauseCode(entity.getRootCauseCode())
                .approvedBy(entity.getApprovedBy())
                .movementSetId(entity.getMovementSetId())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private CountEntity toEntity(CountDocument count) {
        return CountEntity.builder()
                .id(count.getId())
                .legalEntityId(count.getLegalEntityId())
                .siteId(count.getSiteId())
                .locationId(count.getLocationId())
                .itemId(count.getItemId())
                .state(count.getState())
                .assignedTo(count.getAssignedTo())
                .countedBy(count.getCountedBy())
                .countedQuantity(count.getCountedQuantity())
                .expectedQuantityAtSubmit(count.getExpectedQuantityAtSubmit())
                .variance(count.getVariance())
                .rootCauseCode(count.getRootCauseCode())
                .approvedBy(count.getApprovedBy())
                .movementSetId(count.getMovementSetId())
                .version(count.getVersion())
                .audit(toAuditInfoEmbeddable(count.getAudit()))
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
