package com.railcab.ims.returns.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.returns.ReturnOrder;
import com.railcab.ims.returns.ReturnOrderRepository;
import com.railcab.ims.returns.persistence.jpa.ReturnOrderEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ReturnOrderJpaRepositoryAdapter implements ReturnOrderRepository {

    private final ReturnOrderJpaSpringRepository springRepository;

    ReturnOrderJpaRepositoryAdapter(ReturnOrderJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReturnOrder save(ReturnOrder returnOrder) {
        return toDomain(springRepository.save(toEntity(returnOrder)));
    }

    @Override
    public Optional<ReturnOrder> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReturnOrder toDomain(ReturnOrderEntity entity) {
        return ReturnOrder.builder()
                .id(entity.getId())
                .originalMovementSetId(entity.getOriginalMovementSetId())
                .legalEntityId(entity.getLegalEntityId())
                .siteId(entity.getSiteId())
                .itemId(entity.getItemId())
                .quantity(entity.getQuantity())
                .lot(entity.getLot())
                .serial(entity.getSerial())
                .customerRef(entity.getCustomerRef())
                .reasonCode(entity.getReasonCode())
                .state(entity.getState())
                .authorisedBy(entity.getAuthorisedBy())
                .receivedQuantity(entity.getReceivedQuantity())
                .holdingLocationId(entity.getHoldingLocationId())
                .grade(entity.getGrade())
                .gradedBy(entity.getGradedBy())
                .disposition(entity.getDisposition())
                .dispositionedBy(entity.getDispositionedBy())
                .dispositionReason(entity.getDispositionReason())
                .dispositionMovementSetId(entity.getDispositionMovementSetId())
                .creditTriggered(entity.isCreditTriggered())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private ReturnOrderEntity toEntity(ReturnOrder returnOrder) {
        return ReturnOrderEntity.builder()
                .id(returnOrder.getId())
                .originalMovementSetId(returnOrder.getOriginalMovementSetId())
                .legalEntityId(returnOrder.getLegalEntityId())
                .siteId(returnOrder.getSiteId())
                .itemId(returnOrder.getItemId())
                .quantity(returnOrder.getQuantity())
                .lot(returnOrder.getLot())
                .serial(returnOrder.getSerial())
                .customerRef(returnOrder.getCustomerRef())
                .reasonCode(returnOrder.getReasonCode())
                .state(returnOrder.getState())
                .authorisedBy(returnOrder.getAuthorisedBy())
                .receivedQuantity(returnOrder.getReceivedQuantity())
                .holdingLocationId(returnOrder.getHoldingLocationId())
                .grade(returnOrder.getGrade())
                .gradedBy(returnOrder.getGradedBy())
                .disposition(returnOrder.getDisposition())
                .dispositionedBy(returnOrder.getDispositionedBy())
                .dispositionReason(returnOrder.getDispositionReason())
                .dispositionMovementSetId(returnOrder.getDispositionMovementSetId())
                .creditTriggered(returnOrder.isCreditTriggered())
                .version(returnOrder.getVersion())
                .audit(toAuditInfoEmbeddable(returnOrder.getAudit()))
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
