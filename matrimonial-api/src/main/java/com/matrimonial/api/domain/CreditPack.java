package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/** Ops-managed one-time-purchase definition, soft-toggled like SubscriptionPlan/PlatformConfigOption. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditPack {
    private String id;

    @NotBlank
    private String name;

    @NotNull
    private DomainEnums.CreditType creditType;

    @Positive
    private int creditAmount;

    @NotNull
    private BigDecimal price;

    @NotBlank
    private String currency;

    private boolean active;

    @NotNull
    private Instant createdAt;
}
