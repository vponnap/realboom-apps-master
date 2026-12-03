package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One row per (profileId, creditType) pair, upserted on every purchase/consumption - same shape as ProfileView/PrivacySetting. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditBalance {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.CreditType creditType;

    private int balance;

    @NotNull
    private Instant updatedAt;
}
