package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PaymentTransaction;
import org.springframework.stereotype.Component;

@Component
class PaymentTransactionEntityMapper {

    PaymentTransactionEntity toEntity(PaymentTransaction transaction) {
        if (transaction == null) {
            return null;
        }
        return PaymentTransactionEntity.builder()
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

    PaymentTransaction toDomain(PaymentTransactionEntity entity) {
        if (entity == null) {
            return null;
        }
        return PaymentTransaction.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .type(entity.getType())
                .referenceId(entity.getReferenceId())
                .amount(entity.getAmount())
                .currency(entity.getCurrency())
                .status(entity.getStatus())
                .gatewayType(entity.getGatewayType())
                .gatewayReference(entity.getGatewayReference())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
