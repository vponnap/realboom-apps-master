package com.rider.onboardingservice.dto;

import lombok.Builder;
import lombok.Data;

/** Result of uploading a file for one DOCUMENT field. */
@Data
@Builder
public class DocumentUploadResponse {
    private String fieldKey;
    private String documentId;
    private String fileName;
    private String contentType;
    private long sizeBytes;
}
