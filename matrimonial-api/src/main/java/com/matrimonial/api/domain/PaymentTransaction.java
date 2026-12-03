package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A payment attempt - one row per purchase, whether it's a subscription plan or a credit
 * pack (see referenceId). Never mutated after reaching a terminal DomainEnums.PaymentStatus
 * (SUCCEEDED/FAILED/CANCELLED/EXPIRED) - see PaymentTransactionService.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentTransaction {
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.PaymentTransactionType type;

    @NotBlank
    private String referenceId;

    @NotNull
    private BigDecimal amount;

    @NotBlank
    private String currency;

    @NotNull
    private DomainEnums.PaymentStatus status;

    @NotNull
    private DomainEnums.PaymentGatewayType gatewayType;

    private String gatewayReference;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
