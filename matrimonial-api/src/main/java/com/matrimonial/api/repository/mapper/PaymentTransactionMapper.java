package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.repository.document.PaymentTransactionDocument;
import org.springframework.stereotype.Component;

@Component
public class PaymentTransactionMapper {

    public PaymentTransactionDocument toDocument(PaymentTransaction transaction) {
        if (transaction == null) {
            return null;
        }
        return PaymentTransactionDocument.builder()
                .id(transaction.getId())
                .profileId(transaction.getProfileId())
                .type(transaction.getType())
                .referenceId(transaction.getReferenceId())
                .amount(transaction.getAmount())
                .currency(transaction.getCurrency())
                .status(transaction.getStatus())
                .gatewayType(transaction.getGatewayType())
                .gatewayReference(transaction.getGatewayReference())
                .createdAt(transaction.getCreatedAt())
                .updatedAt(transaction.getUpdatedAt())
                .build();
    }

    public PaymentTransaction toDomain(PaymentTransactionDocument document) {
        if (document == null) {
            return null;
        }
        return PaymentTransaction.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .type(document.getType())
                .referenceId(document.getReferenceId())
                .amount(document.getAmount())
                .currency(document.getCurrency())
                .status(document.getStatus())
                .gatewayType(document.getGatewayType())
                .gatewayReference(document.getGatewayReference())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
