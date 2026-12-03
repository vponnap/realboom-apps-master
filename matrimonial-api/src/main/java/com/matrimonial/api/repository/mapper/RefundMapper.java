package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.repository.document.RefundDocument;
import org.springframework.stereotype.Component;

@Component
public class RefundMapper {

    public RefundDocument toDocument(Refund refund) {
        if (refund == null) return null;
        return RefundDocument.builder()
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

    public Refund toDomain(RefundDocument document) {
        if (document == null) return null;
        return Refund.builder()
                .id(document.getId())
                .paymentTransactionId(document.getPaymentTransactionId())
                .profileId(document.getProfileId())
                .amount(document.getAmount())
                .currency(document.getCurrency())
                .status(document.getStatus())
                .issuedByUserId(document.getIssuedByUserId())
                .reason(document.getReason())
                .gatewayReference(document.getGatewayReference())
                .entitlementOutcome(document.getEntitlementOutcome())
                .failureReason(document.getFailureReason())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
