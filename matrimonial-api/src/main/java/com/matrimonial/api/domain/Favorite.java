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
public class Favorite {
    private String id;

    @NotBlank
    private String profileId;

    @NotBlank
    private String favoritedProfileId;

    @NotNull
    private Instant createdAt;
}
