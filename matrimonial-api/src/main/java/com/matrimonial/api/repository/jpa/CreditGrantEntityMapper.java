package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CreditGrant;
import org.springframework.stereotype.Component;

@Component
class CreditGrantEntityMapper {

    CreditGrantEntity toEntity(CreditGrant grant) {
        if (grant == null) {
            return null;
        }
        return CreditGrantEntity.builder()
                .id(grant.getId())
                .profileId(grant.getProfileId())
                .creditType(grant.getCreditType())
                .creditAmount(grant.getCreditAmount())
                .paymentTransactionId(grant.getPaymentTransactionId())
                .createdAt(grant.getCreatedAt())
                .build();
    }

    CreditGrant toDomain(CreditGrantEntity entity) {
        if (entity == null) {
            return null;
        }
        return CreditGrant.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .creditType(entity.getCreditType())
                .creditAmount(entity.getCreditAmount())
                .paymentTransactionId(entity.getPaymentTransactionId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
