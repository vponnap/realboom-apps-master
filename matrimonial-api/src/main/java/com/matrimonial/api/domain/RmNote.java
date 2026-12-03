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
 * Append-only RM interaction log entry - one per note an ops user records about a
 * profile (a call summary, an outreach attempt, anything worth remembering next time
 * someone follows up). Not tied to whichever RM is currently assigned, so the history
 * survives a reassignment.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmNote {
    private String id;

    @NotBlank
    private String profileId;

    @NotBlank
    private String opsUserId;

    @NotBlank
    @Size(max = 2000)
    private String note;

    @NotNull
    private Instant createdAt;
}
