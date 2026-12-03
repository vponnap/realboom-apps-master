package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * profileAId/profileBId are lexicographically normalized at creation (smaller id first)
 * so there is exactly one Conversation row per pair, regardless of who messaged first.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Conversation {
    private String id;

    @NotBlank
    private String profileAId;

    @NotBlank
    private String profileBId;

    @NotNull
    private Instant createdAt;
}
