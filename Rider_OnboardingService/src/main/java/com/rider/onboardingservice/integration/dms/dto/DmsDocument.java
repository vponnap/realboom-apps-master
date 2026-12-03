package com.rider.onboardingservice.integration.dms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Subset of Rider_DMS's DocumentResponse this service needs. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DmsDocument(
        String id,
        String category,
        String ownerId,
        String originalFileName,
        String storedFileName,
        String contentType,
        long sizeBytes,
        String scanStatus) {
}
