package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * profileAId/profileBId are lexicographically normalized at creation (smaller id first,
 * see Conversation) so there is exactly one MutualMatch row per pair, regardless of which
 * side's Interest triggered it.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MutualMatch {
    private String id;

    @NotBlank
    private String profileAId;

    @NotBlank
    private String profileBId;

    private String originInterestId;

    @NotNull
    private DomainEnums.MutualMatchStatus status;

    @NotNull
    private Instant createdAt;

    private Instant unmatchedAt;

    private String unmatchedByProfileId;
}
