package com.railcab.ims.transfer.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.transfer.TransferOrder;
import com.railcab.ims.transfer.TransferOrderRepository;
import com.railcab.ims.transfer.persistence.mongo.TransferOrderDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class TransferOrderMongoRepositoryAdapter implements TransferOrderRepository {

    private final TransferOrderMongoSpringRepository springRepository;

    TransferOrderMongoRepositoryAdapter(TransferOrderMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public TransferOrder save(TransferOrder transferOrder) {
        return toDomain(springRepository.save(toDocument(transferOrder)));
    }

    @Override
    public Optional<TransferOrder> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private TransferOrder toDomain(TransferOrderDocument doc) {
        return TransferOrder.builder()
                .id(doc.getId())
                .sourceEntityId(doc.getSourceEntityId())
                .sourceSiteId(doc.getSourceSiteId())
                .sourceLocationId(doc.getSourceLocationId())
                .destEntityId(doc.getDestEntityId())
                .destSiteId(doc.getDestSiteId())
                .destLocationId(doc.getDestLocationId())
                .itemId(doc.getItemId())
                .quantity(doc.getQuantity())
                .lot(doc.getLot())
                .serial(doc.getSerial())
                .state(doc.getState())
                .priceMethod(doc.getPriceMethod())
                .transferPrice(doc.getTransferPrice())
                .currency(doc.getCurrency())
                .fxRate(doc.getFxRate())
                .despatchedAt(doc.getDespatchedAt())
                .receivedAt(doc.getReceivedAt())
                .despatchMovementSetId(doc.getDespatchMovementSetId())
                .receiptMovementSetId(doc.getReceiptMovementSetId())
                .actualReceivedQuantity(doc.getActualReceivedQuantity())
                .discrepancyNoted(doc.isDiscrepancyNoted())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private TransferOrderDocument toDocument(TransferOrder transferOrder) {
        return TransferOrderDocument.builder()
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
                .audit(toAuditInfoDocument(transferOrder.getAudit()))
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
