package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySale;
import org.springframework.stereotype.Component;

/** Maps {@link MatrimonySale} to and from its JPA entity. */
@Component
class MatrimonySaleEntityMapper {

    MatrimonySaleEntity toEntity(MatrimonySale domain) {
        if (domain == null) {
            return null;
        }
        return MatrimonySaleEntity.builder()
                .id(domain.getId())
                .tenantId(domain.getTenantId())
                .eventId(domain.getEventId())
                .kind(domain.getKind())
                .source(domain.getSource())
                .referenceId(domain.getReferenceId())
                .profileId(domain.getProfileId())
                .customerUserId(domain.getCustomerUserId())
                .collectorUserId(domain.getCollectorUserId())
                .operatorType(domain.getOperatorType())
                .franchiseId(domain.getFranchiseId())
                .agentUserId(domain.getAgentUserId())
                .amount(domain.getAmount())
                .refundedAmount(domain.getRefundedAmount())
                .firstSentAt(domain.getFirstSentAt())
                .currency(domain.getCurrency())
                .occurredOn(domain.getOccurredOn())
                .status(domain.getStatus())
                .attempts(domain.getAttempts())
                .nextAttemptAt(domain.getNextAttemptAt())
                .lastError(domain.getLastError())
                .postedAt(domain.getPostedAt())
                .createdAt(domain.getCreatedAt())
                .updatedAt(domain.getUpdatedAt())
                .version(domain.getVersion())
                .build();
    }

    MatrimonySale toDomain(MatrimonySaleEntity entity) {
        if (entity == null) {
            return null;
        }
        return MatrimonySale.builder()
                .id(entity.getId())
                .tenantId(entity.getTenantId())
                .eventId(entity.getEventId())
                .kind(entity.getKind())
                .source(entity.getSource())
                .referenceId(entity.getReferenceId())
                .profileId(entity.getProfileId())
                .customerUserId(entity.getCustomerUserId())
                .collectorUserId(entity.getCollectorUserId())
                .operatorType(entity.getOperatorType())
                .franchiseId(entity.getFranchiseId())
                .agentUserId(entity.getAgentUserId())
                .amount(entity.getAmount())
                .refundedAmount(entity.getRefundedAmount())
                .firstSentAt(entity.getFirstSentAt())
                .currency(entity.getCurrency())
                .occurredOn(entity.getOccurredOn())
                .status(entity.getStatus())
                .attempts(entity.getAttempts())
                .nextAttemptAt(entity.getNextAttemptAt())
                .lastError(entity.getLastError())
                .postedAt(entity.getPostedAt())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion())
                .build();
    }
}
