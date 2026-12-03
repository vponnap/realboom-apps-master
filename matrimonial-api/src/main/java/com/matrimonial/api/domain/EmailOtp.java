package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One row per user (upsert semantics, exactly like PhoneOtp) - a new send overwrites
 * whatever code was pending, so only the most recently emailed code is ever valid.
 * Deliberately a separate table from EmailVerificationToken (the older link-based
 * flow, kept working for any link already sitting in someone's inbox): that table's
 * `token` column is UNIQUE, which a 6-digit code would collide on across users.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailOtp {
    private String id;

    @NotBlank
    private String userId;

    @NotBlank
    private String code;

    @NotNull
    private Instant expiresAt;

    private boolean used;

    @NotNull
    private Instant createdAt;
}
