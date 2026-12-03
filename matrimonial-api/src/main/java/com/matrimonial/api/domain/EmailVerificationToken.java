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
public class EmailVerificationToken {
    private String id;

    @NotBlank
    private String userId;

    @NotBlank
    private String token;

    @NotNull
    private Instant expiresAt;

    private boolean used;

    @NotNull
    private Instant createdAt;
}
