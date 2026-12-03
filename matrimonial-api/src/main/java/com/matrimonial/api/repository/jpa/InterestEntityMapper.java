package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Interest;
import org.springframework.stereotype.Component;

@Component
class InterestEntityMapper {

    InterestEntity toEntity(Interest interest) {
        if (interest == null) {
            return null;
        }
        return InterestEntity.builder()
                .id(interest.getId())
                .senderProfileId(interest.getSenderProfileId())
                .receiverProfileId(interest.getReceiverProfileId())
                .status(interest.getStatus())
                .createdAt(interest.getCreatedAt())
                .updatedAt(interest.getUpdatedAt())
                .build();
    }

    Interest toDomain(InterestEntity entity) {
        if (entity == null) {
            return null;
        }
        return Interest.builder()
                .id(entity.getId())
                .senderProfileId(entity.getSenderProfileId())
                .receiverProfileId(entity.getReceiverProfileId())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
