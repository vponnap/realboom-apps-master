package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.repository.document.InterestDocument;
import org.springframework.stereotype.Component;

@Component
public class InterestMapper {

    public InterestDocument toDocument(Interest interest) {
        if (interest == null) {
            return null;
        }
        return InterestDocument.builder()
                .id(interest.getId())
                .senderProfileId(interest.getSenderProfileId())
                .receiverProfileId(interest.getReceiverProfileId())
                .status(interest.getStatus())
                .createdAt(interest.getCreatedAt())
                .updatedAt(interest.getUpdatedAt())
                .build();
    }

    public Interest toDomain(InterestDocument document) {
        if (document == null) {
            return null;
        }
        return Interest.builder()
                .id(document.getId())
                .senderProfileId(document.getSenderProfileId())
                .receiverProfileId(document.getReceiverProfileId())
                .status(document.getStatus())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
