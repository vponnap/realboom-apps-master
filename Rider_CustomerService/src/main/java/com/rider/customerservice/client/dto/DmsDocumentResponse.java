package com.rider.customerservice.client.dto;

import java.time.Instant;

/**
 * Mirrors Rider_DMS's {@code com.railcab.dms.document.dto.DocumentResponse} — the persisted
 * metadata shape returned for an uploaded document. Kept as this service's own local copy
 * per this repo's no-shared-contracts convention (only the fields this service actually
 * uses are consumed; the rest are carried through for API-shape compatibility).
 */
public record DmsDocumentResponse(
        String id,
        String category,
        String ownerId,
        String originalFileName,
        String storedFileName,
        String publicUrl,
        String provider,
        String versionId,
        String checksumSha256,
        String contentType,
        long sizeBytes,
        String status,
        String scanStatus,
        String scanMessage,
        Instant retentionUntil,
        boolean legalHold,
        Instant createdAt
) {
}
