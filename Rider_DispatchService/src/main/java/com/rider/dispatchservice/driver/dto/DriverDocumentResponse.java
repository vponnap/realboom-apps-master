package com.rider.dispatchservice.driver.dto;

import com.rider.dispatchservice.client.dto.DmsDocumentResponse;
import com.rider.dispatchservice.driver.model.DriverDocumentType;
import lombok.Builder;
import lombok.Value;

import java.time.Instant;

/**
 * Driver-facing view of a document stored in DMS, with the DMS "category" string mapped
 * back onto the driver-facing {@link DriverDocumentType} enum.
 */
@Value
@Builder
public class DriverDocumentResponse {
    String documentId;
    DriverDocumentType documentType;
    String originalFileName;
    String contentType;
    long sizeBytes;
    String status;
    String scanStatus;
    Instant createdAt;

    public static DriverDocumentResponse from(DriverDocumentType type, DmsDocumentResponse doc) {
        return DriverDocumentResponse.builder()
                .documentId(doc.id())
                .documentType(type)
                .originalFileName(doc.originalFileName())
                .contentType(doc.contentType())
                .sizeBytes(doc.sizeBytes())
                .status(doc.status())
                .scanStatus(doc.scanStatus())
                .createdAt(doc.createdAt())
                .build();
    }
}
