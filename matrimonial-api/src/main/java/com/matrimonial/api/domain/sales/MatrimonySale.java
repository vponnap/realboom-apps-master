package com.matrimonial.api.domain.sales;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One matrimony sale waiting to be, or already, posted to the Wallet-only ledger as a SALE journal. The row is the queue (the
 * local outbox): it is written when the sale happens and a background job posts it, so a sale is never lost when the franchise
 * service or Wallet is down. {@code eventId} is unique and is the idempotency key of every call made for it, so posting it twice
 * books nothing twice. The organization is the customer's (from their token at sign-up), never a value from a request body.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MatrimonySale {
    private String id;
    private String tenantId;
    /** The sale's idempotency key and ledger event id (see MatrimonySalesConstants). */
    private String eventId;
    private MatrimonySaleEnums.SaleKind kind;
    private MatrimonySaleEnums.PaymentSource source;
    /** The payment transaction id of a gateway sale, the profile id of an offline onboarding fee. */
    private String referenceId;
    private String profileId;
    private String customerUserId;
    /** Who collected an offline sale's cash: recorded on the journal as the collector, never paid a share for it. */
    private String collectorUserId;
    /** Null until the operator is resolved (UAM was down when the sale was recorded); resolved once, then never changed. */
    private MatrimonySaleEnums.OperatorType operatorType;
    /** The franchise of a FRANCHISE sale; null for the organization. */
    private String franchiseId;
    /**
     * The agent of record of a franchise sale (who collected an offline fee, or brought in the customer of a gateway purchase), kept
     * for reference only: it is never sent as the posting's agent, so the plan's AGENT share is never paid to them (owner decision:
     * on a matrimony sale an agent earns only the Wallet activation commission). Always null for an ORGANIZATION sale.
     */
    private String agentUserId;
    /** What the buyer paid. */
    private BigDecimal amount;
    /**
     * What refunds took off the sale before it was ever sent to the ledger (null: nothing); the sale is posted for
     * {@code amount - refundedAmount}, and a sale refunded in full is CANCELLED instead of posted.
     */
    private BigDecimal refundedAmount;
    /**
     * When the sale was first sent to the franchise ledger (null: never). From then on a refund is never taken off the row (the
     * ledger may already hold the full sale): it waits until the sale is POSTED and is then posted as a reversal.
     */
    private Instant firstSentAt;
    private String currency;
    private LocalDate occurredOn;
    private MatrimonySaleEnums.PostingStatus status;
    private int attempts;
    private Instant nextAttemptAt;
    private String lastError;
    private Instant postedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}
