package com.rider.workflowservice.dto;

import java.util.Date;

/** A file attached to a task; {@code documentId} is its id in the document store. */
public record AttachmentResponse(String documentId, String taskId, String fileName, String contentType, long sizeBytes,
                                 String uploadedBy, Date uploadedAt) {
}
