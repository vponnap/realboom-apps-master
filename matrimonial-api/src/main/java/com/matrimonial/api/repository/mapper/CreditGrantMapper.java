package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.CreditGrant;
import com.matrimonial.api.repository.document.CreditGrantDocument;
import org.springframework.stereotype.Component;

@Component
public class CreditGrantMapper {

    public CreditGrantDocument toDocument(CreditGrant grant) {
        if (grant == null) {
            return null;
        }
        return CreditGrantDocument.builder()
                .id(grant.getId())
                .profileId(grant.getProfileId())
                .creditType(grant.getCreditType())
                .creditAmount(grant.getCreditAmount())
                .paymentTransactionId(grant.getPaymentTransactionId())
                .createdAt(grant.getCreatedAt())
                .build();
    }

    public CreditGrant toDomain(CreditGrantDocument document) {
        if (document == null) {
            return null;
        }
        return CreditGrant.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .creditType(document.getCreditType())
                .creditAmount(document.getCreditAmount())
                .paymentTransactionId(document.getPaymentTransactionId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
