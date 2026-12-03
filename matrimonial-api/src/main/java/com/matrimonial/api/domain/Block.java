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
public class Block {
    private String id;

    @NotBlank
    private String blockerProfileId;

    @NotBlank
    private String blockedProfileId;

    @NotNull
    private Instant createdAt;
}
