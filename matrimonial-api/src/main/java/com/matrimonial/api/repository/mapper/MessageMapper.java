package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Message;
import com.matrimonial.api.repository.document.MessageDocument;
import org.springframework.stereotype.Component;

@Component
public class MessageMapper {

    public MessageDocument toDocument(Message message) {
        if (message == null) {
            return null;
        }
        return MessageDocument.builder()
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

    public Message toDomain(MessageDocument document) {
        if (document == null) {
            return null;
        }
        return Message.builder()
                .id(document.getId())
                .conversationId(document.getConversationId())
                .senderProfileId(document.getSenderProfileId())
                .content(document.getContent())
                .attachmentFileRef(document.getAttachmentFileRef())
                .attachmentContentType(document.getAttachmentContentType())
                .attachmentFileName(document.getAttachmentFileName())
                .attachmentSizeBytes(document.getAttachmentSizeBytes())
                .sentAt(document.getSentAt())
                .readAt(document.getReadAt())
                .deletedAt(document.getDeletedAt())
                .senderReaction(document.getSenderReaction())
                .recipientReaction(document.getRecipientReaction())
                .build();
    }
}
