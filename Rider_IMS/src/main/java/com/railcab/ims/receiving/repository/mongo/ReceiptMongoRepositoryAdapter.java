package com.railcab.ims.receiving.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.receiving.ReceiptDocument;
import com.railcab.ims.receiving.ReceiptLine;
import com.railcab.ims.receiving.ReceiptRepository;
import com.railcab.ims.receiving.persistence.mongo.ReceiptLineDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ReceiptMongoRepositoryAdapter implements ReceiptRepository {

    private final ReceiptMongoSpringRepository springRepository;

    ReceiptMongoRepositoryAdapter(ReceiptMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReceiptDocument save(ReceiptDocument receipt) {
        return toDomain(springRepository.save(toDocument(receipt)));
    }

    @Override
    public Optional<ReceiptDocument> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReceiptDocument toDomain(com.railcab.ims.receiving.persistence.mongo.ReceiptDocument doc) {
        return ReceiptDocument.builder()
                .id(doc.getId())
                .reference(doc.getReference())
                .sourceType(doc.getSourceType())
                .sourceRef(doc.getSourceRef())
                .legalEntityId(doc.getLegalEntityId())
                .siteId(doc.getSiteId())
                .supplierRef(doc.getSupplierRef())
                .blindReason(doc.getBlindReason())
                .blindApprover(doc.getBlindApprover())
                .state(doc.getState())
                .lines(toLines(doc.getLines()))
                .movementSetId(doc.getMovementSetId())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private com.railcab.ims.receiving.persistence.mongo.ReceiptDocument toDocument(ReceiptDocument receipt) {
        return com.railcab.ims.receiving.persistence.mongo.ReceiptDocument.builder()
                .id(receipt.getId())
                .reference(receipt.getReference())
                .sourceType(receipt.getSourceType())
                .sourceRef(receipt.getSourceRef())
                .legalEntityId(receipt.getLegalEntityId())
                .siteId(receipt.getSiteId())
                .supplierRef(receipt.getSupplierRef())
                .blindReason(receipt.getBlindReason())
                .blindApprover(receipt.getBlindApprover())
                .state(receipt.getState())
                .lines(toLineDocuments(receipt.getLines()))
                .movementSetId(receipt.getMovementSetId())
                .version(receipt.getVersion())
                .audit(toAuditInfoDocument(receipt.getAudit()))
                .build();
    }

    private List<ReceiptLine> toLines(List<ReceiptLineDocument> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLine).toList();
    }

    private List<ReceiptLineDocument> toLineDocuments(List<ReceiptLine> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLineDocument).toList();
    }

    private ReceiptLine toLine(ReceiptLineDocument line) {
        return ReceiptLine.builder()
                .itemId(line.getItemId())
                .expectedQuantity(line.getExpectedQuantity())
                .receivedQuantity(line.getReceivedQuantity())
                .lot(line.getLot())
                .serial(line.getSerial())
                .expiryDate(line.getExpiryDate())
                .unitCost(line.getUnitCost())
                .destLocationId(line.getDestLocationId())
                .requiresInspection(line.isRequiresInspection())
                .overToleranceApproved(line.isOverToleranceApproved())
                .overToleranceApprover(line.getOverToleranceApprover())
                .damaged(line.isDamaged())
                .notes(line.getNotes())
                .build();
    }

    private ReceiptLineDocument toLineDocument(ReceiptLine line) {
        return ReceiptLineDocument.builder()
                .itemId(line.getItemId())
                .expectedQuantity(line.getExpectedQuantity())
                .receivedQuantity(line.getReceivedQuantity())
                .lot(line.getLot())
                .serial(line.getSerial())
                .expiryDate(line.getExpiryDate())
                .unitCost(line.getUnitCost())
                .destLocationId(line.getDestLocationId())
                .requiresInspection(line.isRequiresInspection())
                .overToleranceApproved(line.isOverToleranceApproved())
                .overToleranceApprover(line.getOverToleranceApprover())
                .damaged(line.isDamaged())
                .notes(line.getNotes())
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
