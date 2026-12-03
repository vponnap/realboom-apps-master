package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class PhotoVerificationQueueItemResponse {
    private String photoId;
    private String profileId;
    private String profileFullName;
    private String contentType;
    private long sizeBytes;
    private Instant createdAt;
}
