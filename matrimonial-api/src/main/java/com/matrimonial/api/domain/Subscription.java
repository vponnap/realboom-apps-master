package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One row per purchase-or-renewal, not one row kept forever per profile - a renewal creates a new row rather than extending the old one, so purchase history stays intact. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Subscription {
    private String id;

    @NotBlank
    private String profileId;

    @NotBlank
    private String planId;

    @NotBlank
    private String paymentTransactionId;

    @NotNull
    private Instant startedAt;

    @NotNull
    private Instant expiresAt;

    @NotNull
    private DomainEnums.SubscriptionStatus status;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
