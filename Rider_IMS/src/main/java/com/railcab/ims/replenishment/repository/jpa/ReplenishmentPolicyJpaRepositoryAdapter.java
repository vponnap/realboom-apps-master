package com.railcab.ims.replenishment.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.replenishment.ReplenishmentPolicy;
import com.railcab.ims.replenishment.ReplenishmentPolicyRepository;
import com.railcab.ims.replenishment.persistence.jpa.ReplenishmentPolicyEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ReplenishmentPolicyJpaRepositoryAdapter implements ReplenishmentPolicyRepository {

    private final ReplenishmentPolicyJpaSpringRepository springRepository;

    ReplenishmentPolicyJpaRepositoryAdapter(ReplenishmentPolicyJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReplenishmentPolicy save(ReplenishmentPolicy policy) {
        return toDomain(springRepository.save(toEntity(policy)));
    }

    @Override
    public Optional<ReplenishmentPolicy> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private ReplenishmentPolicy toDomain(ReplenishmentPolicyEntity entity) {
        return ReplenishmentPolicy.builder()
                .id(entity.getId())
                .itemId(entity.getItemId())
                .siteId(entity.getSiteId())
                .policyType(entity.getPolicyType())
                .minLevel(entity.getMinLevel())
                .maxLevel(entity.getMaxLevel())
                .reorderPoint(entity.getReorderPoint())
                .reorderQuantity(entity.getReorderQuantity())
                .orderPeriodDays(entity.getOrderPeriodDays())
                .averageDailyDemand(entity.getAverageDailyDemand())
                .demandStdDevDaily(entity.getDemandStdDevDaily())
                .leadTimeDays(entity.getLeadTimeDays())
                .leadTimeStdDevDays(entity.getLeadTimeStdDevDays())
                .targetServiceLevel(entity.getTargetServiceLevel())
                .moq(entity.getMoq())
                .orderMultiple(entity.getOrderMultiple())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private ReplenishmentPolicyEntity toEntity(ReplenishmentPolicy policy) {
        return ReplenishmentPolicyEntity.builder()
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
                .audit(toAuditInfoEmbeddable(policy.getAudit()))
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
