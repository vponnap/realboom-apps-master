package com.matrimonial.api.domain.sales;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The reversal of a matrimony sale after its purchase was refunded (fully or in part). Like {@link MatrimonySale} the row is the
 * queue: it is written when Ops issues the refund and a background job applies it, so a reversal is never lost while the franchise
 * service or Wallet is down. {@code eventId} ({@code MATRIMONY:SALE_REVERSAL:<refundId>}) is unique and is the idempotency key of
 * every call made for it. The organization is the sale's own, copied from the stored sale, never taken from a request.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MatrimonySaleReversal {
    private String id;
    private String tenantId;
    /** The reversal's idempotency key and ledger refund event id. */
    private String eventId;
    /** The event id of the sale it reverses. */
    private String saleEventId;
    private String refundId;
    private String paymentTransactionId;
    /** What is given back: the refund, never more than the sale. */
    private BigDecimal amount;
    private String currency;
    private MatrimonySaleEnums.ReversalStatus status;
    private int attempts;
    private Instant nextAttemptAt;
    private String lastError;
    private Instant postedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}
