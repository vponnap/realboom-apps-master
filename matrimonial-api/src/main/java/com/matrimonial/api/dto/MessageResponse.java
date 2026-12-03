package com.matrimonial.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageResponse {
    private String id;
    private String conversationId;
    private String senderProfileId;
    private String content;

    /** Echoed straight back from the send request - see SendMessageRequest.clientMessageId.
     *  Null for a message this client did not send. */
    private String clientMessageId;

    /** Attachment metadata, all null for a plain text message. Bytes come from
     *  GET /api/v1/matrimony/messages/attachments/{fileRef}. */
    private String attachmentFileRef;
    private String attachmentContentType;
    private String attachmentFileName;
    private Long attachmentSizeBytes;
    private Instant sentAt;
    private Instant readAt;
    private boolean deleted;

    /** The emoji the message's sender and the other member reacted with; null = none (and always null for a deleted message). */
    private String senderReaction;
    private String recipientReaction;
}
