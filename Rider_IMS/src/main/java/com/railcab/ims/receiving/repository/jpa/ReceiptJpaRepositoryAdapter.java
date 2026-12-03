package com.railcab.ims.receiving.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.receiving.ReceiptDocument;
import com.railcab.ims.receiving.ReceiptLine;
import com.railcab.ims.receiving.ReceiptRepository;
import com.railcab.ims.receiving.persistence.jpa.ReceiptEntity;
import com.railcab.ims.receiving.persistence.jpa.ReceiptLineEmbeddable;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ReceiptJpaRepositoryAdapter implements ReceiptRepository {

    private final ReceiptJpaSpringRepository springRepository;

    ReceiptJpaRepositoryAdapter(ReceiptJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReceiptDocument save(ReceiptDocument receipt) {
        return toDomain(springRepository.save(toEntity(receipt)));
    }

    @Override
    public Optional<ReceiptDocument> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReceiptDocument toDomain(ReceiptEntity entity) {
        return ReceiptDocument.builder()
                .id(entity.getId())
                .reference(entity.getReference())
                .sourceType(entity.getSourceType())
                .sourceRef(entity.getSourceRef())
                .legalEntityId(entity.getLegalEntityId())
                .siteId(entity.getSiteId())
                .supplierRef(entity.getSupplierRef())
                .blindReason(entity.getBlindReason())
                .blindApprover(entity.getBlindApprover())
                .state(entity.getState())
                .lines(toLines(entity.getLines()))
                .movementSetId(entity.getMovementSetId())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private ReceiptEntity toEntity(ReceiptDocument receipt) {
        return ReceiptEntity.builder()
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
                .lines(toLineEmbeddables(receipt.getLines()))
                .movementSetId(receipt.getMovementSetId())
                .version(receipt.getVersion())
                .audit(toAuditInfoEmbeddable(receipt.getAudit()))
                .build();
    }

    private List<ReceiptLine> toLines(List<ReceiptLineEmbeddable> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLine).toList();
    }

    private List<ReceiptLineEmbeddable> toLineEmbeddables(List<ReceiptLine> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLineEmbeddable).toList();
    }

    private ReceiptLine toLine(ReceiptLineEmbeddable line) {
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

    private ReceiptLineEmbeddable toLineEmbeddable(ReceiptLine line) {
        return ReceiptLineEmbeddable.builder()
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
