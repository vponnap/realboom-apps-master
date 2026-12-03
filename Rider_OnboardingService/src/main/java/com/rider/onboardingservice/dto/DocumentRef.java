package com.rider.onboardingservice.dto;

import lombok.Builder;
import lombok.Data;

/**
 * A DOCUMENT field of a submission's schema together with what was uploaded for it. The file
 * itself lives in Rider_DMS; {@code documentId} is its DMS id (also the field's stored answer).
 */
@Data
@Builder
public class DocumentRef {
    private String fieldKey;
    private String label;
    private String documentCategory;
    /** The field's Rider_DMS document type code; null when the form names none. */
    private String documentType;
    private String documentId;
    private String fileName;
    private String contentType;
    private Long sizeBytes;
    /** false = the stored answer is not a document in DMS (e.g. a file name an older app saved
     *  without uploading); null = unknown (DMS could not be asked). */
    private Boolean stored;
}
