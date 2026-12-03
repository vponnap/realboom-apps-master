package com.railcab.ims.transfer.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.transfer.TransferOrder;
import com.railcab.ims.transfer.TransferOrderRepository;
import com.railcab.ims.transfer.persistence.jpa.TransferOrderEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class TransferOrderJpaRepositoryAdapter implements TransferOrderRepository {

    private final TransferOrderJpaSpringRepository springRepository;

    TransferOrderJpaRepositoryAdapter(TransferOrderJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public TransferOrder save(TransferOrder transferOrder) {
        return toDomain(springRepository.save(toEntity(transferOrder)));
    }

    @Override
    public Optional<TransferOrder> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private TransferOrder toDomain(TransferOrderEntity entity) {
        return TransferOrder.builder()
                .id(entity.getId())
                .sourceEntityId(entity.getSourceEntityId())
                .sourceSiteId(entity.getSourceSiteId())
                .sourceLocationId(entity.getSourceLocationId())
                .destEntityId(entity.getDestEntityId())
                .destSiteId(entity.getDestSiteId())
                .destLocationId(entity.getDestLocationId())
                .itemId(entity.getItemId())
                .quantity(entity.getQuantity())
                .lot(entity.getLot())
                .serial(entity.getSerial())
                .state(entity.getState())
                .priceMethod(entity.getPriceMethod())
                .transferPrice(entity.getTransferPrice())
                .currency(entity.getCurrency())
                .fxRate(entity.getFxRate())
                .despatchedAt(entity.getDespatchedAt())
                .receivedAt(entity.getReceivedAt())
                .despatchMovementSetId(entity.getDespatchMovementSetId())
                .receiptMovementSetId(entity.getReceiptMovementSetId())
                .actualReceivedQuantity(entity.getActualReceivedQuantity())
                .discrepancyNoted(entity.isDiscrepancyNoted())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private TransferOrderEntity toEntity(TransferOrder transferOrder) {
        return TransferOrderEntity.builder()
                .id(transferOrder.getId())
                .sourceEntityId(transferOrder.getSourceEntityId())
                .sourceSiteId(transferOrder.getSourceSiteId())
                .sourceLocationId(transferOrder.getSourceLocationId())
                .destEntityId(transferOrder.getDestEntityId())
                .destSiteId(transferOrder.getDestSiteId())
                .destLocationId(transferOrder.getDestLocationId())
                .itemId(transferOrder.getItemId())
                .quantity(transferOrder.getQuantity())
                .lot(transferOrder.getLot())
                .serial(transferOrder.getSerial())
                .state(transferOrder.getState())
                .priceMethod(transferOrder.getPriceMethod())
                .transferPrice(transferOrder.getTransferPrice())
                .currency(transferOrder.getCurrency())
                .fxRate(transferOrder.getFxRate())
                .despatchedAt(transferOrder.getDespatchedAt())
                .receivedAt(transferOrder.getReceivedAt())
                .despatchMovementSetId(transferOrder.getDespatchMovementSetId())
                .receiptMovementSetId(transferOrder.getReceiptMovementSetId())
                .actualReceivedQuantity(transferOrder.getActualReceivedQuantity())
                .discrepancyNoted(transferOrder.isDiscrepancyNoted())
                .version(transferOrder.getVersion())
                .audit(toAuditInfoEmbeddable(transferOrder.getAudit()))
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
