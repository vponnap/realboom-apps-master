package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "messages")
public class MessageDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String conversationId;

    @NotBlank
    private String senderProfileId;

    /** Null for an attachment-only message - see attachmentFileRef. */
    @Size(max = 2000)
    private String content;

    /** See Message.attachmentFileRef. */
    private String attachmentFileRef;
    private String attachmentContentType;
    private String attachmentFileName;
    private Long attachmentSizeBytes;

    @NotNull
    private Instant sentAt;

    private Instant readAt;

    private Instant deletedAt;

    /** See Message.senderReaction. */
    private String senderReaction;

    /** See Message.recipientReaction. */
    private String recipientReaction;
}
