package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Message;
import org.springframework.stereotype.Component;

@Component
class MessageEntityMapper {

    MessageEntity toEntity(Message message) {
        if (message == null) {
            return null;
        }
        return MessageEntity.builder()
                .id(message.getId())
                .conversationId(message.getConversationId())
                .senderProfileId(message.getSenderProfileId())
                .content(message.getContent())
                .attachmentFileRef(message.getAttachmentFileRef())
                .attachmentContentType(message.getAttachmentContentType())
                .attachmentFileName(message.getAttachmentFileName())
                .attachmentSizeBytes(message.getAttachmentSizeBytes())
                .sentAt(message.getSentAt())
                .readAt(message.getReadAt())
                .deletedAt(message.getDeletedAt())
                .senderReaction(message.getSenderReaction())
                .recipientReaction(message.getRecipientReaction())
                .build();
    }

    Message toDomain(MessageEntity entity) {
        if (entity == null) {
            return null;
        }
        return Message.builder()
                .id(entity.getId())
                .conversationId(entity.getConversationId())
                .senderProfileId(entity.getSenderProfileId())
                .content(entity.getContent())
                .attachmentFileRef(entity.getAttachmentFileRef())
                .attachmentContentType(entity.getAttachmentContentType())
                .attachmentFileName(entity.getAttachmentFileName())
                .attachmentSizeBytes(entity.getAttachmentSizeBytes())
                .sentAt(entity.getSentAt())
                .readAt(entity.getReadAt())
                .deletedAt(entity.getDeletedAt())
                .senderReaction(entity.getSenderReaction())
                .recipientReaction(entity.getRecipientReaction())
                .build();
    }
}
