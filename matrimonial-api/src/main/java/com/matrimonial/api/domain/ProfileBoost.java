package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One row per profile (like RmAssignment) - activating again just pushes boostedUntil further out. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileBoost {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private Instant boostedUntil;

    @NotNull
    private Instant updatedAt;
}
