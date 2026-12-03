package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Metadata-only view of a stored file (see FileStorageService) - deliberately excludes
 * the raw bytes, since a moderation queue listing many photos shouldn't load every
 * image's full content just to show who uploaded what and when.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MediaSummary {
    private String id;
    private String ownerId;
    private String contentType;
    private long sizeBytes;
    private boolean verified;
    private Instant verifiedAt;
    private String verifiedByUserId;
    private Instant createdAt;
}
