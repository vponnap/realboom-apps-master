package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Append-only audit row: one per ops decision. Profile.reviewStatus holds the current
 * state; this is the history of how it got there.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileReview {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.ReviewStatus status;

    @NotBlank
    private String reviewerUserId;

    @NotNull
    private Instant reviewedAt;

    @Size(max = 1000)
    private String notes;

    @NotNull
    private Instant createdAt;
}
