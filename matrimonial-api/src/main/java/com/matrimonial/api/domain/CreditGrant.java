package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One row per successful credit-pack purchase - unlike CreditBalance (a running total with no provenance), this is what confirmPurchase checks to stay idempotent on repeat calls. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditGrant {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.CreditType creditType;

    private int creditAmount;

    @NotBlank
    private String paymentTransactionId;

    @NotNull
    private Instant createdAt;
}
