package com.railcab.ims.replenishment.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.replenishment.ReplenishmentPolicy;
import com.railcab.ims.replenishment.ReplenishmentPolicyRepository;
import com.railcab.ims.replenishment.persistence.mongo.ReplenishmentPolicyDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ReplenishmentPolicyMongoRepositoryAdapter implements ReplenishmentPolicyRepository {

    private final ReplenishmentPolicyMongoSpringRepository springRepository;

    ReplenishmentPolicyMongoRepositoryAdapter(ReplenishmentPolicyMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReplenishmentPolicy save(ReplenishmentPolicy policy) {
        return toDomain(springRepository.save(toDocument(policy)));
    }

    @Override
    public Optional<ReplenishmentPolicy> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReplenishmentPolicy toDomain(ReplenishmentPolicyDocument doc) {
        return ReplenishmentPolicy.builder()
                .id(doc.getId())
                .itemId(doc.getItemId())
                .siteId(doc.getSiteId())
                .policyType(doc.getPolicyType())
                .minLevel(doc.getMinLevel())
                .maxLevel(doc.getMaxLevel())
                .reorderPoint(doc.getReorderPoint())
                .reorderQuantity(doc.getReorderQuantity())
                .orderPeriodDays(doc.getOrderPeriodDays())
                .averageDailyDemand(doc.getAverageDailyDemand())
                .demandStdDevDaily(doc.getDemandStdDevDaily())
                .leadTimeDays(doc.getLeadTimeDays())
                .leadTimeStdDevDays(doc.getLeadTimeStdDevDays())
                .targetServiceLevel(doc.getTargetServiceLevel())
                .moq(doc.getMoq())
                .orderMultiple(doc.getOrderMultiple())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private ReplenishmentPolicyDocument toDocument(ReplenishmentPolicy policy) {
        return ReplenishmentPolicyDocument.builder()
                .id(policy.getId())
                .itemId(policy.getItemId())
                .siteId(policy.getSiteId())
                .policyType(policy.getPolicyType())
                .minLevel(policy.getMinLevel())
                .maxLevel(policy.getMaxLevel())
                .reorderPoint(policy.getReorderPoint())
                .reorderQuantity(policy.getReorderQuantity())
                .orderPeriodDays(policy.getOrderPeriodDays())
                .averageDailyDemand(policy.getAverageDailyDemand())
                .demandStdDevDaily(policy.getDemandStdDevDaily())
                .leadTimeDays(policy.getLeadTimeDays())
                .leadTimeStdDevDays(policy.getLeadTimeStdDevDays())
                .targetServiceLevel(policy.getTargetServiceLevel())
                .moq(policy.getMoq())
                .orderMultiple(policy.getOrderMultiple())
                .version(policy.getVersion())
                .audit(toAuditInfoDocument(policy.getAudit()))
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
