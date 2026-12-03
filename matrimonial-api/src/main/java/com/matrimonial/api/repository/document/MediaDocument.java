package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "media")
public class MediaDocument {
    @Id
    private String id;

    @NotBlank
    private String ownerId;

    @NotBlank
    private String contentType;

    @Positive
    private long sizeBytes;

    /** Only on rows written before the move to Rider_DMS; cleared once migrated. */
    private byte[] content;

    /** Rider_DMS document id and object key (category/ownerId/storedFileName) where the bytes are kept. */
    private String dmsDocumentId;

    private String dmsObjectKey;

    @NotNull
    private Instant createdAt;

    private boolean verified;
    private Instant verifiedAt;
    private String verifiedByUserId;
}
