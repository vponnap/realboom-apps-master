package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

/** What an upload returns; the client hands fileRef straight back on the send call. */
@Data
@Builder
public class MessageAttachmentResponse {
    private String fileRef;
    private String contentType;
    private String fileName;
    private Long sizeBytes;
}
