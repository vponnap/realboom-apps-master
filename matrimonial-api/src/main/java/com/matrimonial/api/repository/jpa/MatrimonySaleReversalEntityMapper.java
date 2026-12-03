package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySaleReversal;
import org.springframework.stereotype.Component;

/** Maps {@link MatrimonySaleReversal} to and from its JPA entity. */
@Component
class MatrimonySaleReversalEntityMapper {

    MatrimonySaleReversalEntity toEntity(MatrimonySaleReversal domain) {
        if (domain == null) {
            return null;
        }
        return MatrimonySaleReversalEntity.builder()
                .id(domain.getId())
                .tenantId(domain.getTenantId())
                .eventId(domain.getEventId())
                .saleEventId(domain.getSaleEventId())
                .refundId(domain.getRefundId())
                .paymentTransactionId(domain.getPaymentTransactionId())
                .amount(domain.getAmount())
                .currency(domain.getCurrency())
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

    MatrimonySaleReversal toDomain(MatrimonySaleReversalEntity entity) {
        if (entity == null) {
            return null;
        }
        return MatrimonySaleReversal.builder()
                .id(entity.getId())
                .tenantId(entity.getTenantId())
                .eventId(entity.getEventId())
                .saleEventId(entity.getSaleEventId())
                .refundId(entity.getRefundId())
                .paymentTransactionId(entity.getPaymentTransactionId())
                .amount(entity.getAmount())
                .currency(entity.getCurrency())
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
