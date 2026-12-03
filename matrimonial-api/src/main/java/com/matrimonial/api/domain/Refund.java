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
 * Money sent back for one PaymentTransaction, and the record of what that reversal did to
 * the customer's entitlements.
 *
 * Kept as its own record rather than a status on the transaction, because the two answer
 * different questions and both have to stay true: the transaction says what was charged
 * (and stays SUCCEEDED - the payment really did happen), the refund says what was returned,
 * by whom and why. Collapsing them would erase the original charge from history.
 *
 * Partial refunds are supported by amount, but only one refund per transaction - a second
 * one is rejected rather than accumulated, which keeps "has this been refunded?" a question
 * with one answer.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Refund {
    private String id;

    @NotBlank
    private String paymentTransactionId;

    @NotBlank
    private String profileId;

    @NotNull
    private BigDecimal amount;

    @NotBlank
    private String currency;

    @NotNull
    private DomainEnums.RefundStatus status;

    /** The ops user who issued it - a refund is never automatic. */
    @NotBlank
    private String issuedByUserId;

    @NotBlank
    private String reason;

    /** The gateway's own id for the refund, when it accepted one. */
    private String gatewayReference;

    /** What the reversal did to the customer's entitlement, in plain words, for the audit trail. */
    private String entitlementOutcome;

    /** Why the gateway refused, when it did - kept so ops can act on it without digging through logs. */
    private String failureReason;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
