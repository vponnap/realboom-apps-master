package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Refund;
import org.springframework.stereotype.Component;

@Component
class RefundEntityMapper {

    RefundEntity toEntity(Refund refund) {
        if (refund == null) return null;
        return RefundEntity.builder()
                .id(refund.getId())
                .paymentTransactionId(refund.getPaymentTransactionId())
                .profileId(refund.getProfileId())
                .amount(refund.getAmount())
                .currency(refund.getCurrency())
                .status(refund.getStatus())
                .issuedByUserId(refund.getIssuedByUserId())
                .reason(refund.getReason())
                .gatewayReference(refund.getGatewayReference())
                .entitlementOutcome(refund.getEntitlementOutcome())
                .failureReason(refund.getFailureReason())
                .createdAt(refund.getCreatedAt())
                .updatedAt(refund.getUpdatedAt())
                .build();
    }

    Refund toDomain(RefundEntity entity) {
        if (entity == null) return null;
        return Refund.builder()
                .id(entity.getId())
                .paymentTransactionId(entity.getPaymentTransactionId())
                .profileId(entity.getProfileId())
                .amount(entity.getAmount())
                .currency(entity.getCurrency())
                .status(entity.getStatus())
                .issuedByUserId(entity.getIssuedByUserId())
                .reason(entity.getReason())
                .gatewayReference(entity.getGatewayReference())
                .entitlementOutcome(entity.getEntitlementOutcome())
                .failureReason(entity.getFailureReason())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
