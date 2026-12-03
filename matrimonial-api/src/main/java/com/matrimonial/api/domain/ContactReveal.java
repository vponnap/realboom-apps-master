package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One row per viewer-target pair, once a CONTACT_REVEAL credit has been spent on it - lets ContactRevealService avoid re-charging on repeat views. Subscribers never create rows here (their access is unlimited and computed live). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContactReveal {
    private String id;

    @NotBlank
    private String viewerProfileId;

    @NotBlank
    private String viewedProfileId;

    @NotNull
    private Instant revealedAt;
}
