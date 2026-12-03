package com.rider.onboardingservice.dto;

import com.rider.onboardingservice.domain.SchemaStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/** Read-side view of a persisted onboarding schema version, definition included. */
@Data
@Builder
public class OnboardingSchemaResponse {
    private String id;
    private String typeCode;
    private int version;
    private SchemaStatus status;
    private OnboardingSchemaDefinition definition;
    private Instant publishedAt;
    private Instant createdAt;
}
