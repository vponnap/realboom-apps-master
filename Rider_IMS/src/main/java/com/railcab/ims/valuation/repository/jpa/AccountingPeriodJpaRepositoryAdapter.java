package com.railcab.ims.valuation.repository.jpa;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.valuation.AccountingPeriod;
import com.railcab.ims.valuation.AccountingPeriodRepository;
import com.railcab.ims.valuation.persistence.jpa.AccountingPeriodEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class AccountingPeriodJpaRepositoryAdapter implements AccountingPeriodRepository {

    private final AccountingPeriodJpaSpringRepository springRepository;

    AccountingPeriodJpaRepositoryAdapter(AccountingPeriodJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public AccountingPeriod save(AccountingPeriod period) {
        return toDomain(springRepository.save(toEntity(period)));
    }

    @Override
    public Optional<AccountingPeriod> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<AccountingPeriod> findByLegalEntityIdAndDate(String legalEntityId, LocalDate date) {
        return springRepository.findByLegalEntityIdAndDate(legalEntityId, date).stream().findFirst().map(this::toDomain);
    }

    private AccountingPeriod toDomain(AccountingPeriodEntity entity) {
        return AccountingPeriod.builder()
                .id(entity.getId())
                .legalEntityId(entity.getLegalEntityId())
                .periodStart(entity.getPeriodStart())
                .periodEnd(entity.getPeriodEnd())
                .status(entity.getStatus())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private AccountingPeriodEntity toEntity(AccountingPeriod period) {
        return AccountingPeriodEntity.builder()
                .id(period.getId())
                .legalEntityId(period.getLegalEntityId())
                .periodStart(period.getPeriodStart())
                .periodEnd(period.getPeriodEnd())
                .status(period.getStatus())
                .version(period.getVersion())
                .audit(toAuditInfoEmbeddable(period.getAudit()))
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
