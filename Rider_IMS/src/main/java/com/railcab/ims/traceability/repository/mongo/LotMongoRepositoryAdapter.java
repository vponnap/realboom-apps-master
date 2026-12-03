package com.railcab.ims.traceability.repository.mongo;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.traceability.Lot;
import com.railcab.ims.traceability.LotRepository;
import com.railcab.ims.traceability.persistence.mongo.LotDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class LotMongoRepositoryAdapter implements LotRepository {

    private final LotMongoSpringRepository springRepository;

    LotMongoRepositoryAdapter(LotMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Lot save(Lot lot) {
        return toDomain(springRepository.save(toDocument(lot)));
    }

    @Override
    public Optional<Lot> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<Lot> findByItemId(String itemId) {
        return springRepository.findByItemId(itemId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Lot> findAllocatableByItemOrderByExpiryAsc(String itemId, LocalDate asOf) {
        Sort sort = Sort.by(Sort.Direction.ASC, "expiryDate");
        return springRepository.findAllocatableByItemOrderByExpiryAsc(itemId, asOf, sort).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Lot> findByItemIdAndLotNumberStartingWith(String itemId, String prefix) {
        return springRepository.findByItemIdAndLotNumberStartingWith(itemId, prefix).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Lot> findByRecallId(String recallId) {
        return springRepository.findByRecallId(recallId).stream().map(this::toDomain).toList();
    }

    private Lot toDomain(LotDocument doc) {
        return Lot.builder()
                .id(doc.getId())
                .itemId(doc.getItemId())
                .lotNumber(doc.getLotNumber())
                .manufactureDate(doc.getManufactureDate())
                .expiryDate(doc.getExpiryDate())
                .qualityStatus(doc.getQualityStatus())
                .supplierLot(doc.getSupplierLot())
                .coaDocumentRef(doc.getCoaDocumentRef())
                .parentLotIds(doc.getParentLotIds())
                .recallId(doc.getRecallId())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private LotDocument toDocument(Lot lot) {
        return LotDocument.builder()
                .id(lot.getId())
                .itemId(lot.getItemId())
                .lotNumber(lot.getLotNumber())
                .manufactureDate(lot.getManufactureDate())
                .expiryDate(lot.getExpiryDate())
                .qualityStatus(lot.getQualityStatus())
                .supplierLot(lot.getSupplierLot())
                .coaDocumentRef(lot.getCoaDocumentRef())
                .parentLotIds(lot.getParentLotIds())
                .recallId(lot.getRecallId())
                .version(lot.getVersion())
                .audit(toAuditInfoDocument(lot.getAudit()))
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
