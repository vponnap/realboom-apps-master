package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.repository.document.ConversationDocument;
import org.springframework.stereotype.Component;

@Component
public class ConversationMapper {

    public ConversationDocument toDocument(Conversation conversation) {
        if (conversation == null) {
            return null;
        }
        return ConversationDocument.builder()
                .id(conversation.getId())
                .profileAId(conversation.getProfileAId())
                .profileBId(conversation.getProfileBId())
                .createdAt(conversation.getCreatedAt())
                .build();
    }

    public Conversation toDomain(ConversationDocument document) {
        if (document == null) {
            return null;
        }
        return Conversation.builder()
                .id(document.getId())
                .profileAId(document.getProfileAId())
                .profileBId(document.getProfileBId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
