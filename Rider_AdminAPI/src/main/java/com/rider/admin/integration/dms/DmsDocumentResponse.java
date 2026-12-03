package com.rider.admin.integration.dms;

import java.time.Instant;

/**
 * Mirrors Rider_DMS's {@code com.railcab.dms.document.dto.DocumentResponse} — the persisted
 * metadata shape returned for an uploaded document. Copied verbatim from
 * Rider_DispatchService's {@code com.rider.dispatchservice.client.dto.DmsDocumentResponse}.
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
