package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * One payment attempt as a customer-facing receipt. productName is resolved from the
 * transaction's referenceId at read time rather than copied onto the transaction at
 * purchase time - a plan renamed or deactivated afterwards still reads back under its
 * current name, and the transaction stays the single source of truth for what was charged.
 */
@Data
@Builder
public class PaymentTransactionResponse {
    private String id;
    private DomainEnums.PaymentTransactionType type;
    private String referenceId;

    /** The plan/pack name, or null if the product it points at no longer exists. */
    private String productName;

    /** Amount {code, value} (the currency is inside; the separate currency field is gone). */
    private Money amount;
    private DomainEnums.PaymentStatus status;
    private DomainEnums.PaymentGatewayType gatewayType;
    private String gatewayReference;
    private Instant createdAt;
    private Instant updatedAt;
}
