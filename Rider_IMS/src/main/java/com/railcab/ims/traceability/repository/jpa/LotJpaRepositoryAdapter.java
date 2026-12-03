package com.railcab.ims.traceability.repository.jpa;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.traceability.Lot;
import com.railcab.ims.traceability.LotRepository;
import com.railcab.ims.traceability.persistence.jpa.LotEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class LotJpaRepositoryAdapter implements LotRepository {

    private final LotJpaSpringRepository springRepository;

    LotJpaRepositoryAdapter(LotJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Lot save(Lot lot) {
        return toDomain(springRepository.save(toEntity(lot)));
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
        return springRepository.findAllocatableByItemOrderByExpiryAsc(itemId, asOf).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Lot> findByItemIdAndLotNumberStartingWith(String itemId, String prefix) {
        return springRepository.findByItemIdAndLotNumberStartingWith(itemId, prefix).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Lot> findByRecallId(String recallId) {
        return springRepository.findByRecallId(recallId).stream().map(this::toDomain).toList();
    }

    private Lot toDomain(LotEntity entity) {
        return Lot.builder()
                .id(entity.getId())
                .itemId(entity.getItemId())
                .lotNumber(entity.getLotNumber())
                .manufactureDate(entity.getManufactureDate())
                .expiryDate(entity.getExpiryDate())
                .qualityStatus(entity.getQualityStatus())
                .supplierLot(entity.getSupplierLot())
                .coaDocumentRef(entity.getCoaDocumentRef())
                .parentLotIds(entity.getParentLotIds())
                .recallId(entity.getRecallId())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private LotEntity toEntity(Lot lot) {
        return LotEntity.builder()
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
                .audit(toAuditInfoEmbeddable(lot.getAudit()))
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
