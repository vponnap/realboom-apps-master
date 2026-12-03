package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Conversation;
import org.springframework.stereotype.Component;

@Component
class ConversationEntityMapper {

    ConversationEntity toEntity(Conversation conversation) {
        if (conversation == null) {
            return null;
        }
        return ConversationEntity.builder()
                .id(conversation.getId())
                .profileAId(conversation.getProfileAId())
                .profileBId(conversation.getProfileBId())
                .createdAt(conversation.getCreatedAt())
                .build();
    }

    Conversation toDomain(ConversationEntity entity) {
        if (entity == null) {
            return null;
        }
        return Conversation.builder()
                .id(entity.getId())
                .profileAId(entity.getProfileAId())
                .profileBId(entity.getProfileBId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
