package com.rider.customerservice.customer.dto;

import com.rider.customerservice.client.dto.DmsDocumentResponse;

import java.time.Instant;

/**
 * Customer-facing view of a profile photo stored in DMS — the retrieval reference the
 * mobile app needs (DMS document id + its public URL, when the storage provider exposes
 * one) rather than DMS's full internal metadata shape.
 */
public record ProfileImageResponse(
        String documentId,
        String fileName,
        String contentType,
        long sizeBytes,
        String status,
        String url,
        Instant uploadedAt
) {
    public static ProfileImageResponse from(DmsDocumentResponse doc) {
        return new ProfileImageResponse(
                doc.id(), doc.originalFileName(), doc.contentType(), doc.sizeBytes(),
                doc.status(), doc.publicUrl(), doc.createdAt());
    }
}
