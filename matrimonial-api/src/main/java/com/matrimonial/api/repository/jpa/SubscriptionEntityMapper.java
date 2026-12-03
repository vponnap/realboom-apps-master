package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Subscription;
import org.springframework.stereotype.Component;

@Component
class SubscriptionEntityMapper {

    SubscriptionEntity toEntity(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        return SubscriptionEntity.builder()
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

    Subscription toDomain(SubscriptionEntity entity) {
        if (entity == null) {
            return null;
        }
        return Subscription.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .planId(entity.getPlanId())
                .paymentTransactionId(entity.getPaymentTransactionId())
                .startedAt(entity.getStartedAt())
                .expiresAt(entity.getExpiresAt())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
