package com.matrimonial.api.repository.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "messages")
public class MessageEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String conversationId;

    @Column(nullable = false)
    @NotBlank
    private String senderProfileId;

    /** Null for an attachment-only message (a photo sent without a caption); MessagingService rejects a message with neither. */
    @Column(length = 2000)
    @Size(max = 2000)
    private String content;

    /** See Message.attachmentFileRef. Null for a plain text message. */
    private String attachmentFileRef;

    private String attachmentContentType;
    private String attachmentFileName;
    private Long attachmentSizeBytes;

    private Instant sentAt;

    private Instant readAt;

    private Instant deletedAt;

    /** See Message.senderReaction. */
    private String senderReaction;

    /** See Message.recipientReaction. */
    private String recipientReaction;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
