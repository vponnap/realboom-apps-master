package com.railcab.ims.legalentity.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.legalentity.LegalEntity;
import com.railcab.ims.legalentity.LegalEntityRepository;
import com.railcab.ims.legalentity.persistence.jpa.LegalEntityEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class LegalEntityJpaRepositoryAdapter implements LegalEntityRepository {

    private final LegalEntityJpaSpringRepository springRepository;

    LegalEntityJpaRepositoryAdapter(LegalEntityJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public LegalEntity save(LegalEntity legalEntity) {
        return toDomain(springRepository.save(toEntity(legalEntity)));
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

    private LegalEntity toDomain(LegalEntityEntity entity) {
        return LegalEntity.builder()
                .id(entity.getId())
                .code(entity.getCode())
                .name(entity.getName())
                .functionalCurrency(entity.getFunctionalCurrency())
                .allowNegativeStock(entity.isAllowNegativeStock())
                .active(entity.isActive())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private LegalEntityEntity toEntity(LegalEntity legalEntity) {
        return LegalEntityEntity.builder()
                .id(legalEntity.getId())
                .code(legalEntity.getCode())
                .name(legalEntity.getName())
                .functionalCurrency(legalEntity.getFunctionalCurrency())
                .allowNegativeStock(legalEntity.isAllowNegativeStock())
                .active(legalEntity.isActive())
                .version(legalEntity.getVersion())
                .audit(toAuditInfoEmbeddable(legalEntity.getAudit()))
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
