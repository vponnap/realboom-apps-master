package com.railcab.ims.legalentity.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.legalentity.LegalEntity;
import com.railcab.ims.legalentity.LegalEntityRepository;
import com.railcab.ims.legalentity.persistence.mongo.LegalEntityDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class LegalEntityMongoRepositoryAdapter implements LegalEntityRepository {

    private final LegalEntityMongoSpringRepository springRepository;

    LegalEntityMongoRepositoryAdapter(LegalEntityMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public LegalEntity save(LegalEntity legalEntity) {
        return toDomain(springRepository.save(toDocument(legalEntity)));
    }

    @Override
    public Optional<LegalEntity> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<LegalEntity> findByCodeIgnoreCase(String code) {
        return springRepository.findByCodeIgnoreCase(code).map(this::toDomain);
    }

    @Override
    public boolean existsByCodeIgnoreCase(String code) {
        return springRepository.existsByCodeIgnoreCase(code);
    }

    @Override
    public List<LegalEntity> findAll() {
        return springRepository.findAll().stream().map(this::toDomain).toList();
    }

    private LegalEntity toDomain(LegalEntityDocument doc) {
        return LegalEntity.builder()
                .id(doc.getId())
                .code(doc.getCode())
                .name(doc.getName())
                .functionalCurrency(doc.getFunctionalCurrency())
                .allowNegativeStock(doc.isAllowNegativeStock())
                .active(doc.isActive())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private LegalEntityDocument toDocument(LegalEntity legalEntity) {
        return LegalEntityDocument.builder()
                .id(legalEntity.getId())
                .code(legalEntity.getCode())
                .name(legalEntity.getName())
                .functionalCurrency(legalEntity.getFunctionalCurrency())
                .allowNegativeStock(legalEntity.isAllowNegativeStock())
                .active(legalEntity.isActive())
                .version(legalEntity.getVersion())
                .audit(toAuditInfoDocument(legalEntity.getAudit()))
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
