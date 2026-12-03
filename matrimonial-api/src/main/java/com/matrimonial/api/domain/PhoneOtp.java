package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One row per user (upsert semantics, same convention as RmAssignment/PrivacySetting) -
 * a new send overwrites whatever code was pending before, so only the most recently
 * sent code is ever valid. Unlike EmailVerificationToken (a growing history of one-time
 * tokens), phone OTPs have no reason to keep old rows around once superseded.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PhoneOtp {
    private String id;

    @NotBlank
    private String userId;

    @NotBlank
    private String phoneNumber;

    @NotBlank
    private String code;

    @NotNull
    private Instant expiresAt;

    private boolean used;

    @NotNull
    private Instant createdAt;
}
