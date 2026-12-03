package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One search a member ran with a premium filter (the filters a plan unlocks). Kept only so a plan's usage can be reported inside the
 * plan's dates; it holds no search terms, so nothing about what was looked for is stored.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchActivity {
    private String id;
    @NotBlank
    private String profileId;
    @NotNull
    private Instant searchedAt;
}
