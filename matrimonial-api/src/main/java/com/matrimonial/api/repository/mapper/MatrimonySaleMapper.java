package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.repository.document.MatrimonySaleDocument;
import org.springframework.stereotype.Component;

/** Maps {@link MatrimonySale} to and from its Mongo document. */
@Component
public class MatrimonySaleMapper {

    public MatrimonySaleDocument toDocument(MatrimonySale domain) {
        if (domain == null) {
            return null;
        }
        return MatrimonySaleDocument.builder()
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

    public MatrimonySale toDomain(MatrimonySaleDocument document) {
        if (document == null) {
            return null;
        }
        return MatrimonySale.builder()
                .id(document.getId())
                .tenantId(document.getTenantId())
                .eventId(document.getEventId())
                .kind(document.getKind())
                .source(document.getSource())
                .referenceId(document.getReferenceId())
                .profileId(document.getProfileId())
                .customerUserId(document.getCustomerUserId())
                .collectorUserId(document.getCollectorUserId())
                .operatorType(document.getOperatorType())
                .franchiseId(document.getFranchiseId())
                .agentUserId(document.getAgentUserId())
                .amount(document.getAmount())
                .refundedAmount(document.getRefundedAmount())
                .firstSentAt(document.getFirstSentAt())
                .currency(document.getCurrency())
                .occurredOn(document.getOccurredOn())
                .status(document.getStatus())
                .attempts(document.getAttempts())
                .nextAttemptAt(document.getNextAttemptAt())
                .lastError(document.getLastError())
                .postedAt(document.getPostedAt())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .version(document.getVersion())
                .build();
    }
}
