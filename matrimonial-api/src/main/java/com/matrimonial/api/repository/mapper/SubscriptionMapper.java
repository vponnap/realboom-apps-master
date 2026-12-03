package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.repository.document.SubscriptionDocument;
import org.springframework.stereotype.Component;

@Component
public class SubscriptionMapper {

    public SubscriptionDocument toDocument(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        return SubscriptionDocument.builder()
                .id(subscription.getId())
                .profileId(subscription.getProfileId())
                .planId(subscription.getPlanId())
                .paymentTransactionId(subscription.getPaymentTransactionId())
                .startedAt(subscription.getStartedAt())
                .expiresAt(subscription.getExpiresAt())
                .status(subscription.getStatus())
                .createdAt(subscription.getCreatedAt())
                .updatedAt(subscription.getUpdatedAt())
                .build();
    }

    public Subscription toDomain(SubscriptionDocument document) {
        if (document == null) {
            return null;
        }
        return Subscription.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .planId(document.getPlanId())
                .paymentTransactionId(document.getPaymentTransactionId())
                .startedAt(document.getStartedAt())
                .expiresAt(document.getExpiresAt())
                .status(document.getStatus())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
