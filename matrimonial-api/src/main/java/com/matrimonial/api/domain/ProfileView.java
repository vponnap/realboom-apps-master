package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One row per viewer->viewed pair, upserted on every view (viewedAt refreshed rather than
 * a new row inserted) - bounds storage to the number of distinct pairs ever viewed and
 * gives "most recent viewers" ordering for free, instead of an unbounded per-view event log.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileView {
    private String id;

    @NotBlank
    private String viewerProfileId;

    @NotBlank
    private String viewedProfileId;

    @NotNull
    private Instant viewedAt;
}
