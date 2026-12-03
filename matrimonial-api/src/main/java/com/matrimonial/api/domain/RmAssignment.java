package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One row per profile (like PrivacySetting) - the CURRENT relationship-manager
 * assignment. Re-assigning just updates opsUserId/updatedAt in place; RmNote is the
 * append-only interaction history, not this.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmAssignment {
    private String id;

    @NotBlank
    private String profileId;

    @NotBlank
    private String opsUserId;

    @NotNull
    private Instant assignedAt;

    @NotNull
    private Instant updatedAt;
}
