package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * A transaction as ops sees it. Richer than the customer's own PaymentTransactionResponse:
 * it names the customer (a console of opaque profile ids is unusable) and carries any refund
 * inline, so a list row can show "refunded" without a second call per row.
 */
@Data
@Builder
public class OpsPaymentTransactionResponse {
    private String id;
    private String profileId;

    /** Null if the profile has since been deleted - the payment still has to be visible. */
    private String customerName;

    private DomainEnums.PaymentTransactionType type;
    private String referenceId;
    private String productName;
    /** Amount {code, value} (the currency is inside; the separate currency field is gone). */
    private Money amount;
    private DomainEnums.PaymentStatus status;
    private DomainEnums.PaymentGatewayType gatewayType;
    private String gatewayReference;
    private Instant createdAt;
    private Instant updatedAt;

    /** Null when this payment has not been refunded. */
    private RefundResponse refund;
}
