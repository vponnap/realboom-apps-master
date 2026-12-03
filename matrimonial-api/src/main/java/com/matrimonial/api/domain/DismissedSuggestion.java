package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * "Not interested" on a suggested match: a private, one-directional hide that keeps a
 * profile out of the viewer's own suggestion list for good.
 *
 * Deliberately NOT a Block (which is mutual, hides the profile everywhere including
 * search, and stops all interaction) and not an Interest (which the other party sees).
 * The dismissed person is never told, is still findable in search, and can still send
 * an interest - this only stops the matching algorithm from putting them back at the top
 * of a list the viewer has already said no to. Same private-bookmark spirit as Favorite,
 * pointing the other way.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DismissedSuggestion {
    private String id;

    @NotBlank
    private String profileId;

    @NotBlank
    private String dismissedProfileId;

    @NotNull
    private Instant createdAt;
}
