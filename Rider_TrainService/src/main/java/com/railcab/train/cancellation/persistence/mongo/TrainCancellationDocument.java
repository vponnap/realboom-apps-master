package com.railcab.train.cancellation.persistence.mongo;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * MongoDB representation of a {@code TrainCancellation} (collection {@code train_cancellations}). The
 * booking is referenced by its numeric id only; there is no join. {@link #version} gives optimistic locking.
 */
@Document(collection = "train_cancellations")
@CompoundIndex(name = "idx_train_cancellations_booking", def = "{'booking_id': 1, 'cancelled_at': 1, '_id': 1}")
@CompoundIndex(name = "idx_train_cancellations_tdr_status", def = "{'tdr_status': 1, 'created_at': -1, '_id': -1}")
@Getter
@Setter
public class TrainCancellationDocument {

    /** Surrogate key from the {@code train_cancellations} sequence. */
    @Id
    private Long id;

    /** Organization the record belongs to; absent for records stored before organizations. */
    @Indexed(name = "idx_train_cancellations_tenant")
    @Field("tenant_id")
    private String tenantId;

    /** Optimistic-lock counter, managed by Spring Data. */
    @Version
    private Long version;

    @Field("booking_id")
    private Long bookingId;

    @Field("client_txn_id")
    private String clientTxnId;

    /** Agent-side cancellation id sent to IRCTC; unique. */
    @Indexed(name = "uk_train_cancellations_agent_can_txn_id", unique = true)
    @Field("agent_can_txn_id")
    private String agentCanTxnId;

    @Field("psgn_token")
    private String psgnToken;

    @Field("cancellation_charges")
    private BigDecimal cancellationCharges;

    /** Currency (ISO 4217) of {@code cancellationCharges}; absent on documents written before it existed (read as INR). */
    @Field("cancellation_charges_currency")
    private String cancellationChargesCurrency;

    @Field("cash_deducted")
    private BigDecimal cashDeducted;

    /** Currency (ISO 4217) of {@code cashDeducted}; absent on documents written before it existed (read as INR). */
    @Field("cash_deducted_currency")
    private String cashDeductedCurrency;

    @Field("refund_amount")
    private BigDecimal refundAmount;

    /** Currency (ISO 4217) of {@code refundAmount}; absent on documents written before it existed (read as INR). */
    @Field("refund_amount_currency")
    private String refundAmountCurrency;

    @Field("irctc_response")
    private String irctcResponse;

    /** Upper-case TDR state. */
    @Field("tdr_status")
    private String tdrStatus;

    @Field("cancelled_at")
    private Instant cancelledAt;

    @Field("created_at")
    private Instant createdAt;

    @Field("updated_at")
    private Instant updatedAt;

    @Field("cancel_reason")
    private String cancelReason;

    @Field("tdr_reason_index")
    private String tdrReasonIndex;

    @Field("created_by")
    private String createdBy;

    @Field("updated_by")
    private String updatedBy;
}
