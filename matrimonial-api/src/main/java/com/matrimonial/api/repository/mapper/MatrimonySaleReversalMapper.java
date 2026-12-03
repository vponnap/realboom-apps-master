package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.sales.MatrimonySaleReversal;
import com.matrimonial.api.repository.document.MatrimonySaleReversalDocument;
import org.springframework.stereotype.Component;

/** Maps {@link MatrimonySaleReversal} to and from its Mongo document. */
@Component
public class MatrimonySaleReversalMapper {

    public MatrimonySaleReversalDocument toDocument(MatrimonySaleReversal domain) {
        if (domain == null) {
            return null;
        }
        return MatrimonySaleReversalDocument.builder()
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

    public MatrimonySaleReversal toDomain(MatrimonySaleReversalDocument document) {
        if (document == null) {
            return null;
        }
        return MatrimonySaleReversal.builder()
                .id(document.getId())
                .tenantId(document.getTenantId())
                .eventId(document.getEventId())
                .saleEventId(document.getSaleEventId())
                .refundId(document.getRefundId())
                .paymentTransactionId(document.getPaymentTransactionId())
                .amount(document.getAmount())
                .currency(document.getCurrency())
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
