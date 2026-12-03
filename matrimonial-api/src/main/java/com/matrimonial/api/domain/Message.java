package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Message {
    private String id;

    @NotBlank
    private String conversationId;

    @NotBlank
    private String senderProfileId;

    /** Null for an attachment-only message - see attachmentFileRef. */
    @Size(max = 2000)
    private String content;

    /**
     * An attached image or document, stored through FileStorageService like every other
     * file. Flat fields rather than a nested object so both persistence backends map it
     * without a join or an embedded type.
     *
     * All four are null for a plain text message, which is why content stays optional and
     * the pair of them is validated together - a message must carry text, an attachment, or
     * both, and never neither.
     */
    private String attachmentFileRef;
    private String attachmentContentType;
    private String attachmentFileName;
    private Long attachmentSizeBytes;

    @NotNull
    private Instant sentAt;

    private Instant readAt;

    /** "Delete for everyone" - content is redacted in MessageResponse once set, not erased here. */
    private Instant deletedAt;

    /**
     * One emoji reaction per participant of the conversation: {@code senderReaction} is the sender of this message reacting to
     * it, {@code recipientReaction} the other member. Null = no reaction. Two flat fields rather than a table: a conversation
     * has exactly two members, so a message can carry at most two reactions.
     */
    private String senderReaction;
    private String recipientReaction;
}
