package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * What this app keeps about a stored file: who owns it, what it is, whether ops verified it, and where Rider_DMS holds the
 * bytes ({@code dmsDocumentId} / {@code dmsObjectKey}). {@code legacyContent} is only set on rows written before the move
 * to DMS; it is cleared once a row has been migrated.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MediaRecord {
    private String id;
    private String ownerId;
    private String contentType;
    private long sizeBytes;
    private String dmsDocumentId;
    private String dmsObjectKey;
    private byte[] legacyContent;
    private boolean verified;
    private Instant verifiedAt;
    private String verifiedByUserId;
    private Instant createdAt;
}
