package com.railcab.ims.returns.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.returns.ReturnOrder;
import com.railcab.ims.returns.ReturnOrderRepository;
import com.railcab.ims.returns.persistence.mongo.ReturnOrderDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ReturnOrderMongoRepositoryAdapter implements ReturnOrderRepository {

    private final ReturnOrderMongoSpringRepository springRepository;

    ReturnOrderMongoRepositoryAdapter(ReturnOrderMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReturnOrder save(ReturnOrder returnOrder) {
        return toDomain(springRepository.save(toDocument(returnOrder)));
    }

    @Override
    public Optional<ReturnOrder> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReturnOrder toDomain(ReturnOrderDocument doc) {
        return ReturnOrder.builder()
                .id(doc.getId())
                .originalMovementSetId(doc.getOriginalMovementSetId())
                .legalEntityId(doc.getLegalEntityId())
                .siteId(doc.getSiteId())
                .itemId(doc.getItemId())
                .quantity(doc.getQuantity())
                .lot(doc.getLot())
                .serial(doc.getSerial())
                .customerRef(doc.getCustomerRef())
                .reasonCode(doc.getReasonCode())
                .state(doc.getState())
                .authorisedBy(doc.getAuthorisedBy())
                .receivedQuantity(doc.getReceivedQuantity())
                .holdingLocationId(doc.getHoldingLocationId())
                .grade(doc.getGrade())
                .gradedBy(doc.getGradedBy())
                .disposition(doc.getDisposition())
                .dispositionedBy(doc.getDispositionedBy())
                .dispositionReason(doc.getDispositionReason())
                .dispositionMovementSetId(doc.getDispositionMovementSetId())
                .creditTriggered(doc.isCreditTriggered())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private ReturnOrderDocument toDocument(ReturnOrder returnOrder) {
        return ReturnOrderDocument.builder()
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
                .audit(toAuditInfoDocument(returnOrder.getAudit()))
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
