package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivacySetting {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.VisibilityLevel contactInfoVisibility;

    @NotNull
    private DomainEnums.VisibilityLevel fullProfileVisibility;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
