package com.railcab.ims.valuation.repository.mongo;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.valuation.AccountingPeriod;
import com.railcab.ims.valuation.AccountingPeriodRepository;
import com.railcab.ims.valuation.persistence.mongo.AccountingPeriodDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class AccountingPeriodMongoRepositoryAdapter implements AccountingPeriodRepository {

    private final AccountingPeriodMongoSpringRepository springRepository;

    AccountingPeriodMongoRepositoryAdapter(AccountingPeriodMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public AccountingPeriod save(AccountingPeriod period) {
        return toDomain(springRepository.save(toDocument(period)));
    }

    @Override
    public Optional<AccountingPeriod> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<AccountingPeriod> findByLegalEntityIdAndDate(String legalEntityId, LocalDate date) {
        return springRepository.findByLegalEntityIdAndDate(legalEntityId, date).stream().findFirst().map(this::toDomain);
    }

    private AccountingPeriod toDomain(AccountingPeriodDocument doc) {
        return AccountingPeriod.builder()
                .id(doc.getId())
                .legalEntityId(doc.getLegalEntityId())
                .periodStart(doc.getPeriodStart())
                .periodEnd(doc.getPeriodEnd())
                .status(doc.getStatus())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private AccountingPeriodDocument toDocument(AccountingPeriod period) {
        return AccountingPeriodDocument.builder()
                .id(period.getId())
                .legalEntityId(period.getLegalEntityId())
                .periodStart(period.getPeriodStart())
                .periodEnd(period.getPeriodEnd())
                .status(period.getStatus())
                .version(period.getVersion())
                .audit(toAuditInfoDocument(period.getAudit()))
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
